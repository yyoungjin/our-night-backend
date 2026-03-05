package com.ournight.api_server.api.customer.dto

import com.ournight.api_server.domain.order.model.OrderStatus
import java.math.BigDecimal
import java.util.UUID


data class OrderRequest (
    val tableId: UUID,
    val storeId: UUID,
    val items: List<OrderItemDto>,
)

data class OrderItemDto(
    val menuId: UUID,
    val quantity: Int,
    val requestDetail: String? = null
)

data class OrderResponse(
    val orderId: UUID,
    val storeName: String,
    val tableNumber: Int,
    val totalAmount: BigDecimal,
    val status: OrderStatus,
    val bankName: String,
    val accountNumber: String,
    val items: List<OrderItemResponse>
)

data class OrderItemResponse(
    val menuName: String,
    val quantity: Int,
    val price: BigDecimal
)