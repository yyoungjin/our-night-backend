package com.ournight.api_server.domain.store.view

import com.ournight.api_server.domain.store.domain.StoreType
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

data class StoreTimeSlotCommand(
    val startTime: LocalDateTime,
    val endTime: LocalDateTime,
)

data class StoreOnboardingCreateCommand(
    val type: StoreType,
    val name: String,
    val description: String,
    val timeSlots: List<StoreTimeSlotCommand>,
    val mainImageUrls: List<String>?,
)


data class StoreBasicUpdateCommand(
    val name: String?,
    val description: String?,
    val mainImageUrls: List<String>?,
    val venueId: UUID?,
    val timeSlots: List<StoreTimeSlotCommand>?,
)

data class StoreOpsUpdateCommand(
    val bankName: String?,
    val accountNumber: String?,
    val entranceFee: BigDecimal?,
    val timeLimit: Int?,
    val notice: List<String>?,
)

data class StoreOperatingUpdateCommand(
    val venueId: UUID?,
    val notice: List<String>?,
    val bankName: String?,
    val accountNumber: String?,
    val entranceFee: BigDecimal?,
    val timeLimit: Int?,
)
