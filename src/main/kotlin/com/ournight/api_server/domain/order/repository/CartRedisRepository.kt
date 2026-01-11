package com.ournight.api_server.domain.order.repository

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.domain.notification.event.CartUpdateEvent
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.Duration
import java.util.UUID

@Repository
class CartRedisRepository(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {
    // Lua Script: 수량 변경 (증감) + 삭제 + TTL 갱신 + 최신 상태 반환
    private val updateScriptText = """
        local keyItems = KEYS[1]       -- 장바구니 아이템 해시 키
        local keyMeta = KEYS[2]        -- 장바구니 메타데이터 키 (타임스탬프 저장용)
        
        local menuId = ARGV[1]
        local delta = tonumber(ARGV[2])
        local defaultTtl = tonumber(ARGV[3])
        local requestTs = tonumber(ARGV[4]) 
        
        local lastClearTs = redis.call('HGET', keyMeta, 'lastClearTs')
        if lastClearTs and requestTs <= tonumber(lastClearTs) then
            -- 초기화 시점보다 과거의 요청은 무시 (좀비 방지)
            return redis.call('HGETALL', keyItems)
        end
        
        local tombstoneKey = 'deleted:' .. menuId
        local lastDeleteTs = redis.call('HGET', keyMeta, tombstoneKey)
        if lastDeleteTs and requestTs <= tonumber(lastDeleteTs) then
             -- 해당 메뉴가 삭제된 시점보다 과거의 요청은 무시
             return redis.call('HGETALL', keyItems)
        end
        
        -- 요청 시간이 현재 서버 기록보다 과거라면 무시 (단, lastTs가 없으면 통과)
        local lastTs = redis.call('HGET', keyMeta, 'lastTs')
        if not lastTs or requestTs > tonumber(lastTs) then
            redis.call('HSET', keyMeta, 'lastTs', requestTs)
        end
        
        local currentQty = redis.call('HINCRBY', keyItems, menuId, delta)
        
        if currentQty <= 0 then
            redis.call('HDEL', keyItems, menuId)
        else
            -- [핵심 로직 변경] TTL 관리
            -- 현재 키의 TTL을 확인.
            -- -1: 키는 있는데 만료시간이 없음 (위험! 방금 생성됨)
            -- -2: 키가 없음
            -- > 0: 남은 초
            
            local currentTtl = redis.call('TTL', keyItems)
            
            if currentTtl == -1 then
                -- 키가 있는데 TTL이 없다? -> 방금 HINCRBY로 새로 생겼다는 뜻
                -- 이때만 인자로 받은 defaultTtl을 설정해줍니다.
                redis.call('EXPIRE', keyItems, defaultTtl)
                redis.call('EXPIRE', keyMeta, defaultTtl)
            end
            -- currentTtl > 0 이면? 건드리지 않습니다. (시간이 계속 흐르게 둠)
        end
        
        -- 전체 장바구니 반환
        return redis.call('HGETALL', keyItems)
    """
    private val updateScript = RedisScript.of(updateScriptText, List::class.java)

    private val removeScriptText = """
        local keyItems = KEYS[1]
        local keyMeta = KEYS[2]
        
        local menuId = ARGV[1]
        local ttl = tonumber(ARGV[2])
        local requestTs = tonumber(ARGV[3])

        -- 1. 순서 검증
        local lastTs = redis.call('HGET', keyMeta, 'lastTs')
        if lastTs and tonumber(lastTs) > requestTs then
             return redis.call('HGETALL', keyItems) -- 무시하고 현재 상태 반환
        end
        
        -- [Zombie Guard Setting] 사망 선고 (이 시간 이전의 Add 요청은 모두 무효화됨)
        redis.call('HSET', keyMeta, 'deleted:' .. menuId, requestTs)
        
        -- 2. 메타데이터 업데이트
        redis.call('HSET', keyMeta, 'lastTs', requestTs)
        redis.call('EXPIRE', keyMeta, ttl)

        -- 3. 항목 삭제
        redis.call('HDEL', keyItems, menuId)
        redis.call('EXPIRE', keyItems, ttl)

        return redis.call('HGETALL', keyItems)
    """
    private val removeScript = RedisScript.of(removeScriptText, List::class.java)

    private val clearScriptText = """
        local keyItems = KEYS[1]
        local keyMeta = KEYS[2]
        local ttl = tonumber(ARGV[1])
        local requestTs = tonumber(ARGV[2])

        local lastTs = redis.call('HGET', keyMeta, 'lastTs')
        if lastTs and tonumber(lastTs) > requestTs then
             return 0 -- 실패(무시됨)
        end

        redis.call('HSET', keyMeta, 'lastClearTs', requestTs)
        redis.call('HSET', keyMeta, 'lastTs', requestTs)
        
        redis.call('DEL', keyItems)
        
        redis.call('EXPIRE', keyMeta, ttl)
        return 1 -- 성공
    """
    private val clearScript = RedisScript.of(clearScriptText, Long::class.java)


    fun checkAndSetIdempotency(requestId: String): Boolean {
        // Key: idempotency:{uuid}, Value: "1"
        // TTL: 10초 (따닥 방지용으로 짧게 설정)
        val key = "idempotency:$requestId"
        val isSuccess = redisTemplate.opsForValue()
            .setIfAbsent(key, "1", Duration.ofSeconds(10))

        return isSuccess == true
    }

    fun getCachedMenus(menuIds: List<UUID>): List<CachedMenuDto?> {
        if (menuIds.isEmpty()) return emptyList()

        val keys = menuIds.map { "cache:menu:$it" }
        val jsonList = redisTemplate.opsForValue().multiGet(keys) ?: emptyList()

        return jsonList.map { json ->
            if (json != null) objectMapper.readValue(json, CachedMenuDto::class.java) else null
        }
    }

    fun cacheMenus(menus: List<CachedMenuDto>) {
        if (menus.isEmpty()) return

        val menuMap = menus.associate { "cache:menu:${it.menuId}" to objectMapper.writeValueAsString(it) }

        redisTemplate.opsForValue().multiSet(menuMap)
    }

    fun modifyQuantity(tableId: UUID, menuId: UUID, delta: Int, clientTimestamp: Long): Map<String, Int> {
        val keyItems = getCartKey(tableId)
        val keyMeta = getCartMetaKey(tableId)

        val resultList = redisTemplate.execute(
            updateScript,
            listOf(keyItems, keyMeta),
            menuId.toString(),
            delta.toString(),
            "1800",
            clientTimestamp.toString()
        ) as List<String>

        return resultList.chunked(2).associate { it[0] to it[1].toInt() }
    }

    private fun getCartMetaKey(tableId: UUID) = "cart:$tableId:meta"

    fun getCartItems(tableId: UUID): Map<String, Int> {
        val keyItems = getCartKey(tableId)
        val rawMap = redisTemplate.opsForHash<String, String>().entries(keyItems)
        return rawMap.mapValues { it.value.toInt() }
    }

    fun removeItem(tableId: UUID, menuId: UUID, clientTimestamp: Long) {
        val keyItems = getCartKey(tableId)
        val keyMeta = getCartMetaKey(tableId)

        redisTemplate.execute(
            removeScript,
            listOf(keyItems, keyMeta),
            menuId.toString(),
            "1800",
            clientTimestamp.toString()
        )
    }

    fun clearCart(tableId: UUID, clientTimestamp: Long) {
        val keyItems = getCartKey(tableId)
        val keyMeta = getCartMetaKey(tableId)

        redisTemplate.execute(
            clearScript,
            listOf(keyItems, keyMeta),
            "1800",
            clientTimestamp.toString()
        )
    }

    // 변경 이벤트 발행 (WebSocket 전송용)
    fun publishEvent(storeId: UUID, event: CartUpdateEvent) {
        val json = objectMapper.writeValueAsString(event)
        redisTemplate.convertAndSend("topic:cart:store:$storeId", json)
    }

    private fun getCartKey(tableId: UUID) = "cart:$tableId:items"

    // 세션 초기화
    fun createEmptyCartWithTtl(tableId: UUID, ttlMinutes: Long) {
        val keyMeta = getCartMetaKey(tableId)
        val now = System.currentTimeMillis()

        // 메타데이터에 '세션 시작 시간(sessionStartTs)' 기록
        redisTemplate.opsForHash<String, String>().put(keyMeta, "sessionStartTs", now.toString())
        redisTemplate.opsForHash<String, String>().put(keyMeta, "lastTs", now.toString())

        // TTL 설정 (Minutes -> Seconds)
        redisTemplate.expire(keyMeta, Duration.ofMinutes(ttlMinutes))
    }

    // 현재 세션의 시작 시간 조회
    fun getSessionStartTime(tableId: UUID): Long? {
        val keyMeta = getCartMetaKey(tableId)
        val startTs = redisTemplate.opsForHash<String, String>().get(keyMeta, "sessionStartTs")
        return startTs?.toLong()
    }

}

data class CachedMenuDto(
    val menuId: UUID,
    val name: String,
    val price: BigDecimal,
)