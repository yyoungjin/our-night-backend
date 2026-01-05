package com.ournight.api_server.domain.store.dto

import com.ournight.api_server.domain.store.domain.Menu
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import java.time.LocalDateTime
import java.util.UUID

data class StoreTableDetailResponse(
	val id: UUID?,
	val store: StoreInfo,
	val tableNumber: Int,
	val xPosition: Double,
	val yPosition: Double,
	val floor: Int,
	val capacity: Int,
	val qrLink: String?,
	val createdAt: LocalDateTime?,
	val updatedAt: LocalDateTime?
)

data class StoreInfo(
	val id: UUID?,
	val name: String,
	val description: String,
	val address: String,
	val category: String,
	val universityId: Long?,
	val affiliation: String,
	val bankName: String,
	val accountNumber: String,
	val isActive: Boolean,
	val latitude: Double,
	val longitude: Double,
	val menus: List<Menu>
)

