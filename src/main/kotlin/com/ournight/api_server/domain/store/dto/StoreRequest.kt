package com.ournight.api_server.domain.store.dto

import com.ournight.api_server.domain.store.domain.StoreCategory

data class StoreCreateRequest(
	val name: String,
	val description: String = "",
	val address: String = "",
	val category: StoreCategory = StoreCategory.FESTIVAL,
	val universityId: Long? = null,
	val affiliation: String = "",
	val bankName: String = "",
	val accountNumber: String = "",
	val isActive: Boolean = true,
	val latitude: Double = 0.0,
	val longitude: Double = 0.0
)

data class StoreUpdateRequest(
	val name: String,
	val description: String = "",
	val address: String = "",
	val category: StoreCategory = StoreCategory.FESTIVAL,
	val universityId: Long? = null,
	val affiliation: String = "",
	val bankName: String = "",
	val accountNumber: String = "",
	val isActive: Boolean = true,
	val latitude: Double = 0.0,
	val longitude: Double = 0.0
)

