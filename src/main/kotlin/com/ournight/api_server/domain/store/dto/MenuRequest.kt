package com.ournight.api_server.domain.store.dto

import com.ournight.api_server.domain.store.domain.MenuCategory
import com.ournight.api_server.domain.store.domain.MenuStatus

data class MenuCreateRequest(
	val name: String,
	val price: Int,
	val description: String? = null,
	val imageUrl: String? = null,
	val category: MenuCategory,
	val sequence: Int = 0,
	val isRecommended: Boolean = false,
	val quantity: Int = 0,
	val isUnlimited: Boolean = false,
	val status: MenuStatus = MenuStatus.ON_SALE
)

data class MenuUpdateRequest(
	val name: String,
	val price: Int,
	val description: String? = null,
	val imageUrl: String? = null,
	val category: MenuCategory,
	val sequence: Int = 0,
	val isRecommended: Boolean = false,
	val quantity: Int = 0,
	val isUnlimited: Boolean = false,
	val status: MenuStatus = MenuStatus.ON_SALE
)

