package com.ournight.api_server.domain.order.event

import java.util.UUID
import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.api.client.dto.CartDto
import com.ournight.api_server.api.client.dto.CartItemDto
import com.ournight.api_server.domain.order.repository.CartRepository
import com.ournight.api_server.domain.order.service.CartService
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

data class CartItemUpdatedEvent(
    val tableId: UUID,
    val cartId: UUID,
    val menuId: UUID,
    val quantity: Int
)

data class CartClearedEvent(
    val tableId: UUID,
    val cartId: UUID
)

data class CartItemRemovedEvent(
    val tableId: UUID,
    val cartId: UUID,
    val menuId: UUID
)

@Component
class CartEventListener(
    private val cartService: CartService,
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {

    val log = LoggerFactory.getLogger(CartEventListener::class.java)

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleAnyEvent(event: Any) {
        // 이벤트 타입에 따라 tableId 추출
        val tableId = when (event) {
            is CartItemUpdatedEvent -> event.tableId
            is CartItemRemovedEvent -> event.tableId
            is CartClearedEvent -> event.tableId
            else -> return
        }

        val currentCartDto = cartService.getCart(tableId)

        publish(currentCartDto)
    }

    @Async @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleUpdated(event: CartItemUpdatedEvent) = handleAnyEvent(event)

    @Async @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleRemoved(event: CartItemRemovedEvent) = handleAnyEvent(event)

    @Async @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCleared(event: CartClearedEvent) = handleAnyEvent(event)

    private fun publish(payload: Any) {
        try {
            val json = objectMapper.writeValueAsString(payload)
            // 모든 서버가 수신 -> 각 서버의 WebSocket 세션 중 해당 tableId 구독자에게만 전송
            redisTemplate.convertAndSend("cart-updates", json)
        } catch (e: Exception) {
            log.error("Redis publish failed", e)
        }
    }
}