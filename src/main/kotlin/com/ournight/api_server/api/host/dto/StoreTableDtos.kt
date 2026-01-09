package com.ournight.api_server.api.host.dto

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

data class StoreTableDetailResponse(
	val id: UUID,
	val store: StoreInfo, // 가게 정보 + 메뉴판
	val tableNumber: Int,
	val capacity: Int,
	val qrLink: String?,
	val xPosition: Double,
	val yPosition: Double
)

data class StoreInfo(
	val id: UUID,
	val name: String,
	val description: String?,
	val address: String,
	val category: String,
	val bankName: String?,
	val accountNumber: String?,
	val isActive: Boolean,
	val latitude: Double,
	val longitude: Double,
	val menus: List<StoreMenuResponse>
)


