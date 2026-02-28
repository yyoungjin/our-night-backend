package com.ournight.api_server.api.host.mapper

import com.ournight.api_server.api.host.dto.*
import com.ournight.api_server.domain.store.view.StoreBasicUpdateCommand
import com.ournight.api_server.domain.store.view.StoreDetailResult
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateCommand
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateResult
import com.ournight.api_server.domain.store.view.StoreOpenSlotCommand
import com.ournight.api_server.domain.store.view.StoreOpsUpdateCommand

object HostStoreMapper {

    fun toCommand(dto: StoreOnboardingCreateRequest): StoreOnboardingCreateCommand =
        StoreOnboardingCreateCommand(
            type = dto.type,
            name = dto.name,
            description = dto.description,
            openSlots = dto.openSlots.map { StoreOpenSlotCommand(it.openTime, it.closeTime) },
            mainImageUrls = dto.mainImageUrls,
        )

    fun toCommand(dto: StoreBasicUpdateRequest): StoreBasicUpdateCommand =
        StoreBasicUpdateCommand(
            name = dto.name,
            description = dto.description,
            mainImageUrls = dto.mainImageUrls,
            venueId = dto.venueId,
        )

    fun toCommand(dto: StoreOpsUpdateRequest): StoreOpsUpdateCommand =
        StoreOpsUpdateCommand(
            bankName = dto.bankName,
            accountNumber = dto.accountNumber,
            timeLimit = dto.timeLimit,
            notice = dto.notice,
        )

    fun toResponse(result: StoreOnboardingCreateResult): StoreOnboardingCreateResponse =
        StoreOnboardingCreateResponse(
            groupId = result.groupId,
            storeIds = result.storeIds,
        )

    fun toResponse(result: StoreDetailResult): StoreDetailResponse =
        StoreDetailResponse(
            storeId = result.storeId,
            groupId = result.groupId,
            type = result.type,
            name = result.name,
            description = result.description,
            mainImageUrls = result.mainImageUrls,
            venueId = result.venueId,
            openTime = result.openTime,
            closeTime = result.closeTime,
            bankName = result.bankName,
            accountNumber = result.accountNumber,
            timeLimit = result.timeLimit,
        )
}