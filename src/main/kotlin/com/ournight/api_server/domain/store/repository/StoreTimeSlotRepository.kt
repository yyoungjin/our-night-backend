package com.ournight.api_server.domain.store.repository

import com.ournight.api_server.domain.store.model.StoreTimeSlot
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface StoreTimeSlotRepository : JpaRepository<StoreTimeSlot, UUID> {
}