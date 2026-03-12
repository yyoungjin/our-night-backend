package com.ournight.api_server.api.pos.dto

import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

data class OrderCancelRequest(
    val reason: String? = null,
    val clientRequestId: UUID
)

data class OrderItemIncreaseRequest(
    val quantity: Int,
    val baseOrderItemId: UUID,
)

data class OrderItemDecreaseRequest(
    val quantity: Int,
    val reason: String? = null,
    val clientRequestId: UUID
)

data class OrderItemCancelRequest(
    val reason: String? = null,
    val clientRequestId: UUID
)

data class HallServingResponse(
    val orderItemId: UUID,
    val menuName: String,
    val quantity: Int,
    val tableNumber: Int,
    val status: String,
    val requiresCooking: Boolean,
)

data class HallPaymentResponse(
    val orderId: UUID,
    val tableNumber: Int,
    val totalAmount: BigDecimal,
    val status: String // PENDING_PAYMENT
)

data class HallOrderListResponse(
    val items: List<HallOrderCardDto>,
    val nextCursor: String?,
    val hasNext: Boolean
)

data class HallOrderCardDto(
    val orderId: UUID,
    val tableNo: Int,
    val tableOrderSequence: Int,
    val status: OrderStatus,
    val totalPrice: Int,
    val createdAt: Instant,
    val elapsedMinutes: Long,
    val items: List<HallOrderItemDto>
)

data class HallOrderItemDto(
    val orderItemId: UUID,
    val menuName: String,
    val qty: Int,
    val status: OrderItemStatus
)




