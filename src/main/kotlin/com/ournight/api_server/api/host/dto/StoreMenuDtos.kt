package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.store.domain.MenuStatus
import java.math.BigDecimal
import java.util.UUID

data class StoreMenuCreateRequest(
	val name: String,
	val salePrice: BigDecimal,
	val description: String? = null,
	val imageUrl: String? = null,
	val sequence: Int = 0,
	val isRecommended: Boolean = false,
	val isUnlimited: Boolean = false,
	val status: MenuStatus = MenuStatus.ON_SALE
)

data class StoreMenuUpdateRequest(
	val name: String,
	val salePrice: BigDecimal,
	val description: String? = null,
	val imageUrl: String? = null,
	val sequence: Int = 0,
	val isRecommended: Boolean = false,
	val isUnlimited: Boolean = false,
	val status: MenuStatus
)

data class StoreMenuResponse(
	val id: UUID,
	val name: String,
	val salePrice: BigDecimal,
	val imageUrl: String?,
	val status: MenuStatus
)



