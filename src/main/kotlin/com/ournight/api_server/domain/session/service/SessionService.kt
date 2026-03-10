package com.ournight.api_server.domain.session.service

import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionParticipantStatus
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.store.domain.StoreTable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class SessionService(
    private val tableSessionRepository: TableSessionRepository
) {

    fun createSession(table: StoreTable): TableSession {

        val session = TableSession(
            table = table,
            sessionSeq = table.nextSessionSeq(),
            status = SessionStatus.ACTIVE
        )

        return tableSessionRepository.save(session)
    }

    fun findActiveSession(tableId: UUID): TableSession {
        return tableSessionRepository.findActiveSessionByTableId(tableId)
            ?: throw IllegalStateException("active session 없음")
    }

    fun findActiveSessionOrNull(tableId: UUID): TableSession? {
        return tableSessionRepository.findActiveSessionByTableId(tableId)
    }

    fun moveSession(session: TableSession, targetTable: StoreTable) {
        session.moveTo(targetTable)
    }

    fun mergeSessions(
        sourceSession: TableSession,
        targetSession: TableSession,
        targetTable: StoreTable
    ): TableSession {

        val merged = TableSession(
            table = targetTable,
            sessionSeq = targetTable.nextSessionSeq(),
            status = SessionStatus.ACTIVE
        )

        tableSessionRepository.save(merged)

        copyParticipants(sourceSession, merged)
        copyParticipants(targetSession, merged)

        sourceSession.closeByMerge(merged.id)
        targetSession.closeByMerge(merged.id)

        return merged
    }

    private fun copyParticipants(
        source: TableSession,
        target: TableSession
    ) {

        source.participants
            .filter { it.status == SessionParticipantStatus.ACTIVE }
            .forEach {

                val newParticipant = SessionParticipant(
                    session = target,
                    user = it.user
                )

                target.addParticipant(newParticipant)
            }
    }
}