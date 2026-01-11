package com.ournight.api_server.domain.notification.event

import java.math.BigDecimal
import java.util.UUID

abstract class BaseStoreEvent(
    open val storeId: UUID,
    open val orderId: UUID
)

// 입금 확인 요청 (Hall 대상)
data class PaymentVerificationNeededEvent(
    override val storeId: UUID,
    override val orderId: UUID,
    val tableNumber: String,
    val totalAmount: BigDecimal
) : BaseStoreEvent(storeId, orderId)

// 조리 요청 (Kitchen 대상)
data class CookingRequestedEvent(
    override val storeId: UUID,
    override val orderId: UUID,
    val menuName: String,
    val quantity: Int
) : BaseStoreEvent(storeId, orderId)

// 서빙 요청 (Hall 대상)
data class ServingRequestedEvent(
    override val storeId: UUID,
    override val orderId: UUID,
    val menuName: String,
    val tableNumber: String
) : BaseStoreEvent(storeId, orderId)