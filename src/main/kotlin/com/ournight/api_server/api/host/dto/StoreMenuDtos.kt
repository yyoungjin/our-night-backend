package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.store.domain.StoreMenuStatus
import java.math.BigDecimal
import java.util.UUID

data class StoreMenuCreateRequest(
	val categoryId: UUID,
	val name: String,
	val salePrice: BigDecimal,
	val description: String? = null,
	val imageUrl: String? = null,
	val sequence: Int = 0,
	val isRecommended: Boolean = false,
	val isUnlimited: Boolean = false,
	val status: StoreMenuStatus = StoreMenuStatus.ON_SALE,
	val requiresCooking: Boolean = true,
)

data class StoreMenuUpdateRequest(
	val categoryId: UUID?,
	val name: String,
	val salePrice: BigDecimal,
	val description: String? = null,
	val imageUrl: String? = null,
	val sequence: Int = 0,
	val isRecommended: Boolean = false,
	val isUnlimited: Boolean = false,
	val status: StoreMenuStatus
)

data class StoreMenuResponse(
	val id: UUID,
	val categoryId: UUID,
	val name: String,
	val salePrice: BigDecimal,
	val imageUrl: String?,
	val status: StoreMenuStatus
)

data class StoreMenuCategoryCreateRequest(
	val name: String,
	val sequence: Int
)

data class StoreMenuCategoryUpdateRequest(
	val name: String,
	val sequence: Int
)

data class StoreMenuCategoryHostResponse(
	val id: UUID,
	val name: String,
	val sequence: Int
)



