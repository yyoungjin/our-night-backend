package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.customer.dto.CartDto
import com.ournight.api_server.api.customer.dto.CartItemDto
import com.ournight.api_server.domain.notification.event.CartUpdateEvent
import com.ournight.api_server.domain.order.repository.CachedMenuDto
import com.ournight.api_server.domain.order.repository.CartRedisRepository
import org.springframework.stereotype.Service
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import java.math.BigDecimal
import java.util.UUID

@Service
class CartService(
    private val cartRedisRepository: CartRedisRepository,
    private val storeMenuRepository: StoreMenuRepository,
) {

    fun getCart(tableId: UUID): CartDto {
        // 1. Redis에서 장바구니 아이템(ID, 수량) 가져오기
        val cartItemsMap = cartRedisRepository.getCartItems(tableId) // Map<String(MenuId), Int(Qty)>

        if (cartItemsMap.isEmpty()) {
            return CartDto(tableId = tableId, items = emptyList(), totalPrice = BigDecimal.ZERO)
        }

        // 2. 메뉴 상세 정보 조회 (Redis Cache 먼저 확인)
        val menuIds = cartItemsMap.keys.map { UUID.fromString(it) }
        val cachedMenus = cartRedisRepository.getCachedMenus(menuIds) // List<CachedMenuDto?> (순서 보장됨)

        // 3. 캐시에 없는(null인) 메뉴만 골라서 DB 조회
        val cachedMenuMap = cachedMenus.filterNotNull().associateBy { it.menuId }
        val missingMenuIds = menuIds.filter { !cachedMenuMap.containsKey(it) }

        val finalMenuMap = if (missingMenuIds.isNotEmpty()) {
            val dbMenus = storeMenuRepository.findAllById(missingMenuIds)
            val newCachedMenus = dbMenus.map { CachedMenuDto(it.id!!, it.name, it.salePrice) }

            // 캐시 저장
            cartRedisRepository.cacheMenus(newCachedMenus)

            cachedMenuMap + newCachedMenus.associateBy { it.menuId }
        } else {
            cachedMenuMap
        }

        // 3. DTO 조립
        val cartItemDtos = menuIds.mapNotNull { menuId ->
            val menuInfo = finalMenuMap[menuId] ?: return@mapNotNull null
            val quantity = cartItemsMap[menuId.toString()] ?: 0
            val subTotal = menuInfo.price.multiply(java.math.BigDecimal(quantity))

            CartItemDto(
                menuId = menuId,
                menuName = menuInfo.name,
                price = menuInfo.price,
                quantity = quantity,
                subTotal = subTotal
            )
        }

        return CartDto(
            tableId = tableId,
            items = cartItemDtos,
            totalPrice = cartItemDtos.fold(java.math.BigDecimal.ZERO) { acc, item -> acc.add(item.subTotal) }
        )
    }

    // 장바구니 담기
    fun addItemToCart(
        tableId: UUID,
        storeId: UUID,
        menuId: UUID,
        quantity: Int,
        requestId: String,
        clientTimestamp: Long
    ) {
        // 1. 멱등성 체크
        if (!cartRedisRepository.checkAndSetIdempotency(requestId)) {
            return
        }

        applyQuantityChange(tableId, storeId, menuId, quantity, clientTimestamp)
    }

    /**
     * 수량 변경
     * request.quantity가 +1이면 1개 증가, -1이면 1개 감소.
     * 0 이하면 Lua Script 내부에서 알아서 삭제됨.
     */
    fun updateItemQuantity(
        tableId: UUID,
        storeId: UUID,
        menuId: UUID,
        delta: Int,
        clientTimestamp: Long
    ) {
        applyQuantityChange(tableId, storeId, menuId, delta, clientTimestamp)
    }

    fun removeItemFromCart(tableId: UUID, storeId: UUID, menuId: UUID, clientTimestamp: Long) {
        cartRedisRepository.removeItem(tableId, menuId, clientTimestamp)
        publishCartUpdate(tableId, storeId)
    }

    fun clearCart(tableId: UUID, storeId: UUID, clientTimestamp: Long) {
        cartRedisRepository.clearCart(tableId, clientTimestamp)
        publishCartUpdate(tableId, storeId)
    }

    private fun applyQuantityChange(
        tableId: UUID,
        storeId: UUID,
        menuId: UUID,
        delta: Int,
        clientTimestamp: Long
    ) {
        // 1. Redis Lua Script 실행 (타임스탬프 Guard 포함)
        cartRedisRepository.modifyQuantity(tableId, menuId, delta, clientTimestamp)

        // 2. 변경된 상태 WebSocket 전파 (Topic: storeId 기준)
        publishCartUpdate(tableId, storeId)
    }

    private fun publishCartUpdate(tableId: UUID, storeId: UUID) {
        // 변경 후 전체 장바구니 상태 조회 (캐시 적용된 getCart 재사용)
        val updatedCartDto = getCart(tableId)

        val event = CartUpdateEvent(
            tableId = tableId,
            payload = updatedCartDto
        )
        // Redis Pub/Sub으로 바로 쏘기
        cartRedisRepository.publishEvent(storeId, event)
    }


    /**
     * 테이블 오픈 시 호출: Redis 키 생성 및 TTL 설정
     */
    fun initializeSession(tableId: UUID, storeTimeLimitMinutes: Int) {
        // 기존 데이터 확실히 날리기
        cartRedisRepository.clearCart(tableId, System.currentTimeMillis())

        // TTL 설정: 비즈니스 제한 시간 + 30분 버퍼 (정리 시간 고려)
        val ttlMinutes = storeTimeLimitMinutes.toLong()

        cartRedisRepository.createEmptyCartWithTtl(tableId, ttlMinutes)
    }

    /**
     * 테이블 정리 시 호출: 데이터 즉시 삭제
     */
    fun clearCartSession(tableId: UUID) {
        cartRedisRepository.clearCart(tableId, System.currentTimeMillis())
    }
}