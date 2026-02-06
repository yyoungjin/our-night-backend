package com.ournight.api_server.api.customer.dto

import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.StoreType
import java.math.BigDecimal
import java.util.UUID

// 1. QR 스캔 후 입장 시 응답 (메뉴 제외)
data class CustomerTableResponse(
    val id: UUID,
    val tableNumber: Int,
    val store: CustomerStoreInfo
)

// 2. 입장 시 포함될 가벼운 가게 정보
data class CustomerStoreInfo(
    val id: UUID? = null,
    val name: String,
    val description: String?,
    val address: String,
    val category: StoreType,
    val bankName: String?,
    val accountNumber: String?
)

data class CustomerMenuResponse(
    val id: UUID,
    val name: String,
    val price: BigDecimal,
    val description: String?,
    val imageUrl: String?,
    val isSoldOut: Boolean,
    val isRecommended: Boolean
) {
    // Companion object나 Extension Function 사용
    companion object {
        fun from(entity: StoreMenu): CustomerMenuResponse {
            return CustomerMenuResponse(
                id = entity.id!!,
                name = entity.name,
                price = entity.salePrice,
                description = entity.description,
                imageUrl = entity.imageUrl,
                isSoldOut = entity.status == MenuStatus.NOT_AVAILABLE,
                isRecommended = entity.isRecommended
            )
        }
    }
}