package com.ournight.api_server.domain.store.dto

import com.ournight.api_server.domain.store.domain.StoreType
import java.util.UUID

data class StoreCreateRequest(
	val venueId: UUID, // 필수: 베뉴를 기반으로 스토어 생성
	val name: String,
	val description: String = "",
	val type: StoreType = StoreType.FESTIVAL,
	val bankName: String = "",
	val accountNumber: String = ""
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



