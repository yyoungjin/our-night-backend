package com.ournight.api_server.domain.session.service

import com.ournight.api_server.api.customer.dto.CustomerStoreInfo
import com.ournight.api_server.api.customer.dto.CustomerTableResponse
import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionParticipantStatus
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.session.view.TableClearView
import com.ournight.api_server.domain.session.view.TableMergeView
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class SessionService(
    private val tableSessionRepository: TableSessionRepository,
    private val sessionParticipantRepository: SessionParticipantRepository,
    private val passRepository: PassRepository,
    private val storeTableService: StoreTableService,
) {

    fun createSession(table: StoreTable): TableSession {
        val existing = tableSessionRepository.findActiveSessionByTableId(table.id!!)
        if (existing != null) return existing

        val session = TableSession(
            table = table,
            sessionSeq = table.nextSessionSeq(),
            status = SessionStatus.ACTIVE,
        )
        return tableSessionRepository.save(session)
    }

    @Transactional(readOnly = true)
    fun findActiveSession(tableId: UUID): TableSession {
        return tableSessionRepository.findActiveSessionByTableId(tableId)
            ?: throw BusinessException(ErrorCode.ACTIVE_SESSION_NOT_FOUND)
    }

    @Transactional(readOnly = true)
    fun findActiveSessionOrNull(tableId: UUID): TableSession? {
        return tableSessionRepository.findActiveSessionByTableId(tableId)
    }

    fun moveSession(session: TableSession, targetTable: StoreTable) {
        session.moveTo(targetTable)
    }

    fun addParticipant(
        session: TableSession,
        pass: Pass,
        isHost: Boolean = false,
    ): SessionParticipant {
        val user = pass.user

        require(pass.timeSlot.store.id == session.table.store.id) { "pass와 session의 store가 다릅니다." }
        require(pass.isOrderable()) { "주문 가능한 pass가 아닙니다." }

        val existing = sessionParticipantRepository.findBySessionIdAndUserId(session.id!!, user.id!!)
        if (existing != null) return existing

        val participant = SessionParticipant(
            session = session,
            user = user,
            pass = pass,
            isHost = isHost,
        )

        return sessionParticipantRepository.save(participant)
    }

    fun enterByQr(tableId: UUID, userId: UUID): CustomerTableResponse {
        val table = storeTableService.getTableForUpdate(tableId)
        val store = table.store

        val pass = passRepository.findByUserIdAndStoreId(userId, store.id!!)
            ?: throw BusinessException(ErrorCode.PASS_NOT_FOUND)

        if (!pass.isOrderable()) {
            throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE)
        }

        if (table.status == StoreTableStatus.VACANT) {
            table.occupy()
        }

        val session = createSession(table)

        addParticipant(
            session = session,
            pass = pass,
            isHost = sessionParticipantRepository.countBySessionId(session.id!!) == 0L,
        )

        return CustomerTableResponse(
            id = table.id!!,
            tableNumber = table.tableNumber,
            store = CustomerStoreInfo(
                store.id,
                store.name,
                store.description,
                store.type,
                store.bankName,
                store.accountNumber,
            )
        )
    }

    fun mergeSessions(
        sourceSession: TableSession,
        targetSession: TableSession,
        targetTable: StoreTable,
    ): TableMergeView {
        require(sourceSession.id != targetSession.id) { "같은 session끼리는 merge할 수 없습니다." }

        val merged = TableSession(
            table = targetTable,
            sessionSeq = targetTable.nextSessionSeq(),
            status = SessionStatus.ACTIVE,
        )
        tableSessionRepository.save(merged)

        migrateParticipants(sourceSession, merged)
        migrateParticipants(targetSession, merged)

        sourceSession.closeByMerge(merged.id)
        targetSession.closeByMerge(merged.id)

        return TableMergeView(
            mergedSessionId = merged.id!!,
            sourceTableId = sourceSession.table.id!!,
            targetTableId = targetTable.id!!,
            targetTableStatus = targetTable.status.name,
        )
    }

    fun clearTable(table: StoreTable): TableClearView {
        val activeSession = findActiveSessionOrNull(table.id!!)

        if (activeSession != null) {
            activeSession.participants
                .filter { it.status == SessionParticipantStatus.ACTIVE }
                .forEach { it.leave() }

            activeSession.close()
        }

        table.clear()

        return TableClearView(
            tableId = table.id!!,
            tableNumber = table.tableNumber,
            tableStatus = table.status.name,
            closedSessionId = activeSession?.id,
        )
    }

    private fun migrateParticipants(source: TableSession, target: TableSession) {
        source.participants
            .filter { it.status == SessionParticipantStatus.ACTIVE }
            .forEach { oldParticipant ->
                oldParticipant.leave()

                val existing = sessionParticipantRepository.findBySessionIdAndUserId(
                    target.id!!,
                    oldParticipant.user.id!!,
                )

                if (existing == null) {
                    val newParticipant = SessionParticipant(
                        session = target,
                        user = oldParticipant.user,
                        pass = oldParticipant.pass,
                        isHost = false,
                    )
                    sessionParticipantRepository.save(newParticipant)
                }
            }
    }
}