package com.ournight.api_server.api.pos.dto

import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID


data class KitchenOrderGroupResponse(
    val orderId: UUID,
    val tableNumber: Int,
    val orderedAt: LocalDateTime,
    val items: List<KitchenItemResponse> // 해당 주문 내의 조리 대상 아이템들
)

data class KitchenItemResponse(
    val orderItemId: UUID,
    val menuName: String,
    val quantity: Int,
    val status: String
)

data class OrderItemCancelRequest(
    val reason: String,
)

data class OrderItemQtyDeltaRequest(
    val delta: Int,
    val reason: String? = null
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