package com.ournight.api_server.domain.notification.event

import java.util.UUID
import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.api.customer.dto.CartDto
import com.ournight.api_server.domain.order.service.CartService
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

data class CartUpdateEvent(
    val tableId: UUID,
    val payload: CartDto
)