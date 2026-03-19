package com.ournight.api_server.domain.notification.event

import java.util.UUID

// 조리 요청 (Kitchen 대상)
data class CookingRequestedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val menuName: String,
    val quantity: Int,
    val tableNumber: Int,
    val totalPrice: Int,
    val tableOrderSequence: Int,
    override val eventStatus: String = "OPEN",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

// ---- resolve events ----
data class KitchenCookResolvedEvent(
    override val storeId: UUID,
    val orderItemId: UUID,
    val menuName: String,
    override val eventStatus: String = "RESOLVED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

data class KitchenOrderItemIncreasedEvent(
    override val storeId: UUID,
    val orderId: UUID,
    val orderItemId: UUID,
    val tableNumber: Int,
    val menuName: String,
    val increasedQty: Int,
    val currentQty: Int,
    val totalPrice: Int,
    val tableOrderSequence: Int,
    override val eventStatus: String = "UPDATED",
) : PosEvent {
    override val entityId: UUID get() = orderItemId
}

data class KitchenOrderItemDecreasedEvent(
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

data class KitchenOrderItemCanceledEvent(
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