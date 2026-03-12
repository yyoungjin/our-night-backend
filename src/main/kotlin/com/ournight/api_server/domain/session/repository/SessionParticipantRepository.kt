package com.ournight.api_server.domain.session.repository

import com.ournight.api_server.domain.session.model.SessionParticipant
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface SessionParticipantRepository : JpaRepository<SessionParticipant, UUID> {
    fun findBySessionIdAndPassId(sessionId: UUID, passId: UUID): SessionParticipant?
}