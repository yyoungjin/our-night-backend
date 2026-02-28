package com.ournight.api_server.domain.store.view

import com.ournight.api_server.domain.store.domain.StoreType
import java.time.LocalDateTime
import java.util.UUID

data class StoreOnboardingCreateResult(
    val groupId: UUID?,
    val storeIds: List<UUID>,
)

data class StoreDetailResult(
    val storeId: UUID,
    val groupId: UUID,
    val type: StoreType,

    val name: String,
    val description: String,
    val mainImageUrls: List<String>,
    val venueId: UUID?,

    val openTime: LocalDateTime,
    val closeTime: LocalDateTime,

    val bankName: String,
    val accountNumber: String,
    val timeLimit: Int,
)

