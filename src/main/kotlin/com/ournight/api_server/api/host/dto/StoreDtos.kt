package com.ournight.api_server.api.host.dto

import com.fasterxml.jackson.annotation.JsonFormat
import com.ournight.api_server.domain.store.domain.StoreType
import java.time.LocalDateTime
import java.util.UUID

enum class UpdateScope { one, all }

// ---------- step1 onboarding ----------
data class StoreOpenSlotDto(
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val openTime: LocalDateTime,

	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val closeTime: LocalDateTime,
)

data class StoreOnboardingCreateRequest(
	val type: StoreType,                 // RENTAL / FESTIVAL
	val name: String,
	val description: String = "",
	val openSlots: List<StoreOpenSlotDto>, // 1개 이상
	val mainImageUrls: List<String>? = null,
)

data class StoreOnboardingCreateResponse(
	val groupId: UUID,
	val storeIds: List<UUID>,
)

// ---------- step2 read ----------
data class StoreDetailResponse(
	val storeId: UUID,
	val groupId: UUID,
	val type: StoreType,

	// shared
	val name: String,
	val description: String,
	val mainImageUrls: List<String>? = null,
	val venueId: UUID?,

	// row
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val openTime: LocalDateTime,

	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val closeTime: LocalDateTime,

	// ops
	val bankName: String,
	val accountNumber: String,
	val timeLimit: Int,
)

// ---------- step2 update ----------
data class StoreBasicUpdateRequest(
	val name: String? = null,
	val description: String? = null,
	val mainImageUrls: List<String>? = null,
	val venueId: UUID? = null,
)

data class StoreOpsUpdateRequest(
	val bankName: String? = null,
	val accountNumber: String? = null,
	val timeLimit: Int? = null,
	val notice: List<String>? = null,
)

// ---------- menu bulk response (one/all 공통) ----------
data class StoreBulkUpdateResponse(
	val updatedStoreIds: List<UUID>,
)

data class StoreSlotUpdateCommand(
	val openTime: LocalDateTime?,
	val closeTime: LocalDateTime?,
)

// ---------------------------------------------------------
data class VenueCreateRequest(
	val name: String,
	val address: String,
	val latitude: Double,
	val longitude: Double,
	val detailLocation: String? = null // 예: "대운동장 3번 부스"
)



