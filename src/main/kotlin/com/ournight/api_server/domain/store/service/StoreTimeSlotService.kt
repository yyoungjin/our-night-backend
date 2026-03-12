package com.ournight.api_server.domain.store.service

import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreTimeSlotService(
    private val storeTimeSlotRepository: StoreTimeSlotRepository,
) {
    fun getActiveSlot(storeId: UUID, now: LocalDateTime = LocalDateTime.now()): StoreTimeSlot {
        val slots = storeTimeSlotRepository
            .findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(storeId, now, now)

        return when (slots.size) {
            1 -> slots[0]
            0 -> throw BusinessException(ErrorCode.ACTIVE_TIME_SLOT_NOT_FOUND)
            else -> throw BusinessException(ErrorCode.MULTIPLE_ACTIVE_TIME_SLOTS)
        }
    }
}