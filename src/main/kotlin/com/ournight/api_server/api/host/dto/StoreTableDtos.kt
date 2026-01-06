package com.ournight.api_server.domain.store.dto

import java.util.UUID

data class StoreTableCreateRequest(
	val storeId: UUID,
	val tableNumber: Int,
	val xPosition: Double = 0.0,
	val yPosition: Double = 0.0,
	val capacity: Int = 4,
	val qrLink: String? = null
)

data class StoreTableUpdateRequest(
	val tableNumber: Int,
	val xPosition: Double,
	val yPosition: Double,
	val capacity: Int,
	val qrLink: String?
)

data class StoreTableResponse(
	val id: UUID,
	val tableNumber: Int,
	val capacity: Int,
	val qrLink: String?
)
