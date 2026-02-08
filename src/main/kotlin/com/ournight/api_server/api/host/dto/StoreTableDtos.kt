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



// 테이블 목록 조회용 (가벼운 정보)
data class HostStoreTableResponse(
	val id: UUID,
	val tableNumber: Int,
	val capacity: Int,
	val status: String, // 현재 사용 중인지 여부 확인용
	val qrLink: String?
)

// 테이블 상세/수정용 (좌표 포함)
data class HostStoreTableDetailResponse(
	val id: UUID,
	val tableNumber: Int,
	val xPosition: Double,
	val yPosition: Double,
	val capacity: Int,
	val qrLink: String?
)


