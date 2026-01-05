package com.ournight.api_server.domain.store.dto

import java.util.UUID

data class StoreTableCreateRequest(
	val storeId: UUID,
	val tableNumber: Int,
	val xPosition: Double = 0.0,
	val yPosition: Double = 0.0,
	val floor: Int = 1,
	val capacity: Int = 4,
	val qrLink: String? = null
)

data class StoreTableUpdateRequest(
	val tableNumber: Int,
	val xPosition: Double = 0.0,
	val yPosition: Double = 0.0,
	val floor: Int = 1,
	val capacity: Int = 4,
	val qrLink: String? = null
)

