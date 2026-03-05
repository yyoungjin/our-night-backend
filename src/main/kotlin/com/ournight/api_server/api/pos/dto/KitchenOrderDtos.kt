package com.ournight.api_server.api.pos.dto

import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import java.time.Instant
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

// kitchen order 용

data class KitchenOrderListResponse(
    val items: List<KitchenOrderCardDto>,
    val nextCursor: String?,
    val hasNext: Boolean
)

data class KitchenOrderCardDto(
    val orderId: UUID,
    val tableNo: Int,
    val tableOrderSequence: Int,
    val status: OrderStatus,
    val totalPrice: Int,
    val createdAt: Instant,
    val elapsedMinutes: Long, // 주문 후 경과 시간 (주방에서 중요)
    val items: List<KitchenOrderItemDto>
)

data class KitchenOrderItemDto(
    val orderItemId: UUID,
    val menuName: String,
    val qty: Int,
    val status: OrderItemStatus
)


