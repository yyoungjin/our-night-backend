package com.ournight.api_server.store.dto

data class StoreCreateRequest(
	val name: String,
	val description: String? = null,
	val category: String? = null,
	val universityId: Long? = null,
	val affiliation: String? = null,
	val bankName: String? = null,
	val accountNumber: String? = null,
	val isActive: Boolean = true,
	val latitude: Double? = null,
	val longitude: Double? = null
)

data class StoreUpdateRequest(
	val name: String? = null,
	val description: String? = null,
	val category: String? = null,
	val universityId: Long? = null,
	val affiliation: String? = null,
	val bankName: String? = null,
	val accountNumber: String? = null,
	val isActive: Boolean? = null,
	val latitude: Double? = null,
	val longitude: Double? = null
)

