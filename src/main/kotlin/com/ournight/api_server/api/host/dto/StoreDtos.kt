package com.ournight.api_server.api.host.dto

import com.fasterxml.jackson.annotation.JsonFormat
import com.ournight.api_server.domain.store.domain.StoreType
import java.time.LocalDateTime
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
	val type: String,
	// 운영 일시
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val openTime: LocalDateTime,

	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val closeTime: LocalDateTime,

	// 주점 사진 (이미지 업로드 API를 통해 받은 URL)
	val mainImageUrl: String? = null,
)

data class StoreResponse(
	val id: UUID,
	val name: String,
	val type: String,
	val description: String,
)


data class StoreUpdateRequest(
	val name: String,
	val description: String,
	val type: StoreType,
	val bankName: String,
	val accountNumber: String,
	val isActive: Boolean
)




