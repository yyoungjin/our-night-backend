package com.ournight.api_server.domain.notification.event

import com.ournight.api_server.domain.call.model.CallStatus
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID


interface PosEvent {
    val storeId: UUID
    val entityId: UUID
    val eventStatus: String
}

