package com.ournight.api_server.domain.order.repository

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.domain.notification.event.
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class CartRedisRepository(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {
    // Lua Script: 수량 변경 (증감) + 삭제 + TTL 갱신 + 최신 상태 반환
    private val scriptText = """
        local keyItems = KEYS[1]
        local menuId = ARGV[1]
        local delta = tonumber(ARGV[2])
        local ttl = tonumber(ARGV[3])

        -- 1. 수량 변경 (HINCRBY)
        local currentQty = redis.call('HINCRBY', keyItems, menuId, delta)

        -- 2. 수량이 0 이하면 항목 삭제
        if currentQty <= 0 then
            redis.call('HDEL', keyItems, menuId)
        end

        -- 3. TTL 갱신 (30분)
        redis.call('EXPIRE', keyItems, ttl)

        -- 4. 전체 장바구니 반환 (Map<MenuId, Qty>)
        return redis.call('HGETALL', keyItems)
    """
    private val script = RedisScript.of(scriptText, List::class.java)

    fun modifyQuantity(tableId: UUID, menuId: UUID, delta: Int): Map<String, Int> {
        val keyItems = getCartKey(tableId)

        // Lua Script 실행
        val resultList = redisTemplate.execute(
            script,
            listOf(keyItems), // KEYS[1]
            menuId.toString(),
            delta.toString(),
            "1800" // ARGV[3]: TTL 30분
        ) as List<String> // [menuId, qty, menuId, qty...]

        // List -> Map<String, Int> 변환
        return resultList.chunked(2).associate { it[0] to it[1].toInt() }
    }

    fun getCartItems(tableId: UUID): Map<String, Int> {
        val keyItems = getCartKey(tableId)
        val rawMap = redisTemplate.opsForHash<String, String>().entries(keyItems)
        return rawMap.mapValues { it.value.toInt() }
    }

    fun clearCart(tableId: UUID) {
        val keyItems = getCartKey(tableId)
        redisTemplate.delete(keyItems)
    }

    fun removeItem(tableId: UUID, menuId: UUID) {
        val keyItems = getCartKey(tableId)
        redisTemplate.opsForHash<String, String>().delete(keyItems, menuId.toString())
    }

    //변경 이벤트 발행 (WebSocket 전송용)
    fun publishEvent(event: CartUpdateEvent) {
        val json = objectMapper.writeValueAsString(event)
        redisTemplate.convertAndSend("topic:cart:updates", json)
    }

    private fun getCartKey(tableId: UUID) = "cart:$tableId:items"
}