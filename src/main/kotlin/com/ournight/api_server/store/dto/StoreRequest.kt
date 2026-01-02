package com.ournight.api_server.store.dto

data class StoreCreateRequest(
	val name: String,
	val description: String? = null,
	val address: String,
	val phone: String? = null,
	val isActive: Boolean = true
)

data class StoreUpdateRequest(
	val name: String? = null,
	val description: String? = null,
	val address: String? = null,
	val phone: String? = null,
	val isActive: Boolean? = null
)

