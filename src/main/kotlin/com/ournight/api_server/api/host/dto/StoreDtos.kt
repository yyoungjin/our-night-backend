package com.ournight.api_server.api.host.dto

import com.fasterxml.jackson.annotation.JsonFormat
import com.ournight.api_server.domain.store.domain.StoreType
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

// ---------- step1 onboarding ----------
data class StoreOpenSlotDto(
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val startTime: LocalDateTime,

	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val endTime: LocalDateTime,
)

data class StoreOnboardingCreateRequest(
	val type: StoreType,                   // RENTAL / FESTIVAL
	val name: String,
	val description: String = "",
	val timeSlots: List<StoreOpenSlotDto>, // 1개 이상
	val mainImageUrls: List<String>? = null,
)

data class StoreOnboardingCreateResponse(
	val storeId: UUID,
)

// ---------- read ----------
data class StoreTimeSlotResponse(
	val slotId: UUID,
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val startTime: LocalDateTime,
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val endTime: LocalDateTime,
)

data class StoreDetailResponse(
	val storeId: UUID,
	val type: StoreType,

	val name: String,
	val description: String,
	val mainImageUrls: List<String>? = null,
	val venueId: UUID?,

	val timeSlots: List<StoreTimeSlotResponse>,

	val bankName: String,
	val accountNumber: String,
	val timeLimit: Int,
)

// ---------- update ----------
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

data class StoreTimeSlotsReplaceRequest(
	val timeSlots: List<StoreOpenSlotDto>
)

// ---------------------------------------------------------
data class VenueCreateRequest(
	val name: String,
	val address: String,
	val latitude: Double,
	val longitude: Double,
	val detailLocation: String? = null
)

// store time slot
data class StoreTimeSlotsResponse(
	val slots: List<StoreTimeSlotItemResponse>
)

data class StoreTimeSlotItemResponse(
	val timeSlotId: UUID,
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val startTime: LocalDateTime,
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Seoul")
	val endTime: LocalDateTime,
	val startDate: LocalDate
)