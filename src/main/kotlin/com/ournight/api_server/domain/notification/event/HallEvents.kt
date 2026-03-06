package com.ournight.api_server.domain.notification.event

import com.ournight.api_server.domain.call.model.CallStatus
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

data class CustomerCallEvent(
    override val storeId: UUID,
    val requestId: UUID,
    val tableNumber: Int,
    val optionName: String,
    val callStatus: CallStatus,
    val createdAt: LocalDateTime,
    override val eventStatus: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = requestId
}

// 입금 확인 요청 (Hall 대상)
data class PaymentVerificationNeededEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val tableNumber: String,
    val totalAmount: BigDecimal,
    override val eventStatus: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = orderId
}

// 서빙 요청 (Hall 대상)
data class ServingRequestedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val menuName: String,
    val tableNumber: String,
    override val eventStatus: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

data class HallPaymentResolvedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val tableNumber: String,
    override val eventStatus: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = orderId
}

data class HallServeResolvedEvent(
    override val storeId: UUID,
    val orderItemId: UUID,
    val tableNumber: String,
    override val eventStatus: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

data class CustomerCallResolvedEvent(
    override val storeId: UUID,
    val requestId: UUID,
    val tableNumber: String,
    override val eventStatus: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = requestId
}

data class HallOrderItemIncreasedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val orderItemChangeId: UUID,
    val tableNumber: Int,
    val menuName: String,
    val increasedQty: Int,
    val currentQty: Int,
    override val eventStatus: String = "UPDATED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}


data class HallOrderItemDecreasedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val orderItemChangeId: UUID,
    val tableNumber: Int,
    val menuName: String,
    val decreasedQty: Int,
    val currentQty: Int,
    override val eventStatus: String = "UPDATED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}


data class HallOrderItemCanceledEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val orderItemChangeId: UUID,
    val tableNumber: Int,
    val menuName: String,
    val previousStatus: String,
    override val eventStatus: String = "SUPERSEDED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}