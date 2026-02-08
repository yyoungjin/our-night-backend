package com.ournight.api_server.domain.notification.event

import com.ournight.api_server.domain.call.model.CallStatus
import com.ournight.api_server.domain.order.model.OrderItemStatus
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID


interface PosEvent {
    val storeId: UUID
    val entityId: UUID
    val status: String
}

data class CustomerCallEvent(
    override val storeId: UUID,
    val requestId: UUID,
    val tableNumber: Int,
    val optionName: String,
    val callStatus: CallStatus,
    val createdAt: LocalDateTime,
    override val status: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = requestId
}

// 입금 확인 요청 (Hall 대상)
data class PaymentVerificationNeededEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val tableNumber: String,
    val totalAmount: BigDecimal,
    override val status: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = orderId
}

// 조리 요청 (Kitchen 대상)
data class CookingRequestedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val menuName: String,
    val quantity: Int,
    override val status: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

// 서빙 요청 (Hall 대상)
data class ServingRequestedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val menuName: String,
    val tableNumber: String,
    override val status: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

// ---- resolve events ----

data class HallPaymentResolvedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val tableNumber: String,
    override val status: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = orderId
}

data class KitchenCookResolvedEvent(
    override val storeId: UUID,
    val orderItemId: UUID,
    val menuName: String,
    override val status: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

data class HallServeResolvedEvent(
    override val storeId: UUID,
    val orderItemId: UUID,
    val tableNumber: String,
    override val status: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

data class CustomerCallResolvedEvent(
    override val storeId: UUID,
    val requestId: UUID,
    val tableNumber: String,
    override val status: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = requestId
}

data class OrderItemCanceledEvent(
    override val storeId: UUID,
    val orderItemId: UUID,
    val previousStatus: String,
    override val status: String = "SUPERSEDED",
): PosEvent {
    override val entityId: UUID get() = orderItemId
}