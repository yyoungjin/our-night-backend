package com.ournight.api_server.domain.pass.repository

import com.ournight.api_server.domain.pass.model.Pass
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PassRepository : JpaRepository<Pass, UUID> {
    fun findByUserIdAndTimeSlotId(userId: UUID, slotId: UUID): Pass?

    fun findByUserIdAndStoreId(userId: UUID, storeId: UUID): Pass?
}