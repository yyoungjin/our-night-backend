package com.ournight.api_server.api.client.dto

import jakarta.validation.constraints.Min
import java.math.BigDecimal
import java.util.UUID

// [Response] 장바구니 전체 정보
data class CartDto(
    val tableId: UUID,
    val items: List<CartItemDto>,
    val totalPrice: BigDecimal
) {
    companion object {
        fun empty(tableId: UUID) = CartDto(tableId, emptyList(), BigDecimal.ZERO)
    }
}

// [Response] 장바구니 내 아이템 정보
data class CartItemDto(
    val menuId: UUID,
    val menuName: String,
    val price: BigDecimal,
    val quantity: Int,
    val subTotal: BigDecimal, // price * quantity
    val addedByUserId: UUID
)

data class AddCartItemRequest(
    val tableId: UUID,
    val menuId: UUID,
    @field:Min(value = 1, message = "수량은 1개 이상이어야 합니다.")
    val quantity: Int
)

data class UpdateCartItemRequest(
    val tableId: UUID,
    val menuId: UUID,
    @field:Min(value = 0, message = "수량은 0개 이상이어야 합니다.")
    val quantity: Int
)