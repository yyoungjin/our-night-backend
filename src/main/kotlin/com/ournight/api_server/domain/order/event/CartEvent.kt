package com.ournight.api_server.domain.order.event

import java.util.UUID
import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.api.client.dto.CartDto
import com.ournight.api_server.api.client.dto.CartItemDto
import com.ournight.api_server.domain.order.repository.CartRepository
import com.ournight.api_server.domain.order.service.CartService
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

// 장바구니가 변경되었다는 내부 이벤트
data class CartUpdatedEvent(
    val tableId: UUID,
    val cartId: UUID
)

@Component
class CartEventListener(
    private val cartService: CartService,
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    fun handleCartUpdatedEvent(event: CartUpdatedEvent) {
        val cartDto = cartService.getCart(event.tableId)
        val jsonMessage = objectMapper.writeValueAsString(cartDto)
        redisTemplate.convertAndSend("cart-updates", jsonMessage)
    }
}