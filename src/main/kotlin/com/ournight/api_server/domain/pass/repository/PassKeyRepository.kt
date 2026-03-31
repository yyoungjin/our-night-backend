package com.ournight.api_server.domain.pass.repository

import com.ournight.api_server.domain.pass.model.PassKey
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PassKeyRepository : JpaRepository<PassKey, UUID> {
    fun findBySlotId(slotId: UUID): PassKey?

    fun existsBySlotId(slotId: UUID): Boolean
}