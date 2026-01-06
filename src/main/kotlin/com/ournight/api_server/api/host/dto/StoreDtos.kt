package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.store.domain.StoreType
import java.util.UUID

data class VenueCreateRequest(
	val name: String,
	val address: String,
	val latitude: Double,
	val longitude: Double,
	val detailLocation: String? = null // 예: "대운동장 3번 부스"
)

data class StoreCreateRequest(
	val name: String,
	val description: String = "",
	val type: StoreType = StoreType.FESTIVAL,
	val bankName: String = "",
	val accountNumber: String = "",
	val venueId: UUID? = null, // CASE 1: 일일호프 (RENTAL) -> 기존 베뉴 ID 필수
	val newVenue: VenueCreateRequest? = null // CASE 2: 축제주점 (FESTIVAL) -> 신규 베뉴 정보 필수
)

data class StoreUpdateRequest(
	val name: String,
	val description: String,
	val type: StoreType,
	val bankName: String,
	val accountNumber: String,
	val isActive: Boolean
)

data class StoreResponse(
	val id: UUID,
	val venueId: UUID,
	val name: String,
	val type: String,
	val isActive: Boolean
)



