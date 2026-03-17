package com.ournight.api_server.domain.session.service

import com.ournight.api_server.api.customer.dto.CustomerStoreInfo
import com.ournight.api_server.api.customer.dto.CustomerTableResponse
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.session.view.TableClearView
import com.ournight.api_server.domain.session.view.TableRejoinView
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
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
    private val orderRepository: OrderRepository,
    private val storeTableService: StoreTableService,
    private val storeTimeSlotService: StoreTimeSlotService,
    private val storeTableRepository: StoreTableRepository,
) {
    @Transactional
    fun getOrCreateActiveSession(tableId: UUID): TableSession {
        val table = storeTableRepository.findByIdForUpdate(tableId)
            ?: throw BusinessException(ErrorCode.TABLE_STORE_MISMATCH)

        val existing = tableSessionRepository.findSimpleActiveSessionByTableId(tableId)
        if (existing != null) return existing

        val session = TableSession(
            table = table,
            status = SessionStatus.ACTIVE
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
        require(session.status == SessionStatus.ACTIVE) { "ACTIVE session만 이동할 수 있습니다." }

        val sourceTable = session.table
        if (sourceTable.id == targetTable.id) return

        val targetActiveSession = tableSessionRepository.findActiveSessionByTableId(targetTable.id!!)
        require(targetActiveSession == null || targetActiveSession.id == session.id) {
            "target table에 이미 active session이 있습니다."
        }

        session.moveTo(targetTable)

        if (targetTable.status == StoreTableStatus.VACANT) {
            targetTable.occupy()
        }

        val sourceStillOccupied = tableSessionRepository.findActiveSessionByTableId(sourceTable.id!!) != null
        if (!sourceStillOccupied) {
            sourceTable.clear()
        }
    }

    fun addParticipant(
        session: TableSession,
        pass: Pass,
    ): SessionParticipant {
        require(pass.store.id == session.table.store.id) { "pass와 session의 store가 다릅니다." }
        require(pass.isOrderable()) { "주문 가능한 pass가 아닙니다." }
        require(session.status == SessionStatus.ACTIVE) { "종료된 session에는 참가할 수 없습니다." }

        val existingByPass = sessionParticipantRepository.findByPassId(pass.id!!)
        if (existingByPass != null && existingByPass.session.id != session.id) {
            throw BusinessException(ErrorCode.PASS_ALREADY_JOINED_OTHER_SESSION)
        }

        val existing = sessionParticipantRepository.findBySessionIdAndPassId(
            session.id!!,
            pass.id!!,
        )
        if (existing != null) return existing

        val participant = SessionParticipant(
            session = session,
            pass = pass,
        )

        return sessionParticipantRepository.save(participant)
    }

    fun enterByQr(tableId: UUID, userId: UUID): CustomerTableResponse {
        val table = storeTableService.getTableForUpdate(tableId)
        val store = table.store

        val activeSlot = storeTimeSlotService.getActiveSlot(store.id!!)

        val pass = passRepository.findByUserIdAndTimeSlotId(userId, activeSlot.id!!)
            ?: throw BusinessException(ErrorCode.PASS_NOT_FOUND)

        if (!pass.isOrderable()) {
            throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE)
        }

        if (table.status == StoreTableStatus.VACANT) {
            table.occupy()
        }

        leaveCurrentSession(pass)
        val session = getOrCreateActiveSession(table.id!!)
        addParticipant(session, pass)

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

    fun rejoinParticipants(
        sourceSession: TableSession,
        targetTable: StoreTable,
    ): TableRejoinView {
        require(sourceSession.status == SessionStatus.ACTIVE) { "source session이 ACTIVE가 아닙니다." }

        val targetSession = getOrCreateActiveSession(targetTable.id!!)

        require(sourceSession.id != targetSession.id) { "같은 session으로는 rejoin 할 수 없습니다." }

        val sourceParticipants = sessionParticipantRepository.findAllBySessionId(sourceSession.id!!)

        sourceParticipants.forEach { participant ->
            // 1. source에서 제거
            sessionParticipantRepository.delete(participant)

            // 2. target에 없으면 추가
            val exists = sessionParticipantRepository.findBySessionIdAndPassId(
                targetSession.id!!,
                participant.pass.id!!
            )
            if (exists == null) {
                val newParticipant = SessionParticipant(
                    session = targetSession,
                    pass = participant.pass
                )
                sessionParticipantRepository.save(newParticipant)
            }
        }

        if (targetTable.status == StoreTableStatus.VACANT) {
            targetTable.occupy()
        }

        tryCloseSessionIfEmpty(sourceSession)

        return TableRejoinView(
            targetSessionId = targetSession.id!!,
            sourceTableId = sourceSession.table.id!!,
            targetTableId = targetTable.id!!,
            targetTableStatus = targetTable.status.name,
        )
    }

    fun tryCloseSessionIfEmpty(session: TableSession) {
        if (session.status != SessionStatus.ACTIVE) return

        val hasParticipants = sessionParticipantRepository.existsBySessionId(session.id!!)
        val hasOpenOrders = orderRepository.existsOpenOrderBySessionId(session.id!!)

        if (!hasParticipants && !hasOpenOrders) {
            session.close()
            val table = session.table
            val stillActive = tableSessionRepository.findActiveSessionByTableId(table.id!!) != null
            if (!stillActive) {
                table.clear()
            }
        }
    }

    fun clearTable(table: StoreTable): TableClearView {
        val activeSession = findActiveSessionOrNull(table.id!!)

        if (activeSession != null) {
            val hasOpenOrders = orderRepository.existsOpenOrderBySessionId(activeSession.id!!)
            if (hasOpenOrders) {
                throw BusinessException(ErrorCode.SESSION_HAS_OPEN_ORDERS)
            }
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

    private fun leaveCurrentSession(pass: Pass) {
        val sessionParticipant = sessionParticipantRepository.findByPassId(pass.id!!) ?: return

        val session = sessionParticipant.session

        sessionParticipantRepository.delete(sessionParticipant)

        tryCloseSessionIfEmpty(session)
    }

}