package com.ournight.api_server.domain.session.service

import com.ournight.api_server.api.customer.dto.CustomerStoreInfo
import com.ournight.api_server.api.customer.dto.CustomerTableResponse
import com.ournight.api_server.api.pos.dto.TableClearResponse
import com.ournight.api_server.api.pos.dto.TableMergeResponse
import com.ournight.api_server.api.pos.dto.TableMoveResponse
import com.ournight.api_server.domain.notification.event.OrdersReassignedToSessionEvent
import com.ournight.api_server.domain.notification.service.PosNotificationPublisher
import com.ournight.api_server.domain.notification.service.TableSummaryEventFactory
import com.ournight.api_server.domain.order.model.OrderStatus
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
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime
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
    private val eventPublisher: ApplicationEventPublisher,
    private val tableSummaryEventFactory: TableSummaryEventFactory,
    private val sessionTimeResolver: SessionTimeResolver,
    private val clock: Clock,
) {

    private val LIVE_SESSION_STATUSES = listOf(
        SessionStatus.ACTIVE,
        SessionStatus.TIME_OVER,
    )

    private val OPEN_ORDER_STATUSES = setOf(
        OrderStatus.PAYMENT_REQUESTED,
        OrderStatus.PENDING_PAYMENT,
        OrderStatus.CONFIRMED,
    )

    @Transactional
    fun getOrCreateActiveSession(tableId: UUID): TableSession {
        val table = storeTableRepository.findByIdForUpdate(tableId)
            ?: throw BusinessException(ErrorCode.TABLE_STORE_MISMATCH)

        val activeSlot = storeTimeSlotService.getActiveSlot(table.store.id!!)
        val now = LocalDateTime.now(clock)
        val existing = tableSessionRepository.findSimpleActiveSessionByTableId(tableId)
        if (existing != null) {
            if (existing.status == SessionStatus.TIME_OVER) {
                throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE)
            }
            if (existing.expiresAt == null) {
                refreshSessionExpiresAt(existing)
            }
            if (sessionTimeResolver.resolve(existing, now).timeOver) {
                throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE)
            }
            if (table.status != StoreTableStatus.OCCUPIED) {
                table.status = StoreTableStatus.OCCUPIED
            }
            return existing
        }

        table.status = StoreTableStatus.OCCUPIED

        val session = TableSession(
            table = table,
            timeSlot = activeSlot,
            status = SessionStatus.ACTIVE,
            startedAt = now,
            expiresAt = now.plusMinutes(table.store.timeLimit.toLong()),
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


    @Transactional
    fun moveTable(storeId: UUID, fromTableId: UUID, toTableId: UUID): TableMoveResponse {
        // 1. 조회 및 검증 (영속성 컨텍스트 관리 시작)
        val fromTable = storeTableService.getTable(fromTableId)
        val targetTable = storeTableService.getTable(toTableId)

        storeTableService.validateTableBelongsToStore(fromTable, storeId)
        storeTableService.validateTableBelongsToStore(targetTable, storeId)

        val session = findActiveSession(fromTableId)
        require(session.status in LIVE_SESSION_STATUSES) { "종료되지 않은 session만 이동할 수 있습니다." }

        // 2. 비즈니스 로직 실행
        val openOrders = orderRepository.findBySessionIdAndStatuses(session.id!!, OPEN_ORDER_STATUSES)
        val movedOrderIds = openOrders.mapNotNull { it.id }

        session.moveTo(targetTable)

        // 테이블 물리 상태 변경은 전용 서비스에 위임: 이 안에서 targetTable.occupy()와 fromTable.clear()가 처리됨
        storeTableService.moveTableState(fromTable, targetTable)

        // 3. 이벤트 발행
        if (movedOrderIds.isNotEmpty()) {
            eventPublisher.publishEvent(
                OrdersReassignedToSessionEvent(
                    storeId = storeId,
                    sourceSessionId = session.id!!,
                    targetSessionId = session.id!!,
                    sourceTableId = fromTable.id!!,
                    targetTableId = targetTable.id!!,
                    sourceTableNumber = fromTable.tableNumber,
                    targetTableNumber = targetTable.tableNumber,
                    orderIds = movedOrderIds,
                )
            )
        }

        eventPublisher.publishEvent(tableSummaryEventFactory.create(fromTable.id!!))
        eventPublisher.publishEvent(tableSummaryEventFactory.create(targetTable.id!!))

        // 4. DTO 반환 (엔티티 필드는 트랜잭션 종료 시 Dirty Check로 DB 반영됨)
        return TableMoveResponse(
            sessionId = session.id!!,
            fromTableId = fromTable.id!!,
            toTableId = targetTable.id!!,
            fromTableStatus = fromTable.status.name,
            toTableStatus = targetTable.status.name
        )
    }

    fun addParticipant(
        session: TableSession,
        pass: Pass,
    ): SessionParticipant {
        require(pass.store.id == session.table.store.id) { "pass와 session의 store가 다릅니다." }
        require(pass.isOrderable(LocalDateTime.now(clock))) { "주문 가능한 pass가 아닙니다." }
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

        val saved = sessionParticipantRepository.save(participant)
        refreshSessionExpiresAt(session)
        return saved
    }

    fun enterByQr(tableId: UUID, userId: UUID): CustomerTableResponse {
        val table = storeTableService.getTableForUpdate(tableId)
        joinActiveTableSession(table.id!!, userId)

        return CustomerTableResponse(
            id = table.id!!,
            tableNumber = table.tableNumber,
            store = CustomerStoreInfo(
                table.store.id,
                table.store.name,
                table.store.description,
                table.store.type,
                table.store.bankName,
                table.store.accountNumber,
            )
        )
    }

    fun ensureParticipant(tableId: UUID, userId: UUID) {
        joinActiveTableSession(tableId, userId)
    }

    private fun joinActiveTableSession(tableId: UUID, userId: UUID): SessionParticipant {
        val table = storeTableService.getTableForUpdate(tableId)
        val activeSlot = storeTimeSlotService.getActiveSlot(table.store.id!!)
        val now = LocalDateTime.now(clock)
        val pass = findOrderablePassForSlot(userId, activeSlot)
        val existingParticipant = sessionParticipantRepository.findByPassId(pass.id!!)

        if (
            existingParticipant != null &&
            existingParticipant.session.table.id == table.id &&
            canUseForCustomerEntry(existingParticipant.session, activeSlot, now)
        ) {
            if (table.status != StoreTableStatus.OCCUPIED) {
                table.status = StoreTableStatus.OCCUPIED
            }
            return existingParticipant
        }

        ensureCanEnterTable(pass, table.id!!)
        leaveCurrentSession(pass)

        val session = getOrCreateCustomerEntrySession(table, activeSlot, pass, now)
        val participant = addParticipant(session, pass)
        publishTableSummary(table.id!!)
        return participant
    }

    private fun findOrderablePassForSlot(userId: UUID, activeSlot: StoreTimeSlot): Pass {
        val pass = passRepository.findByUserIdAndTimeSlotId(userId, activeSlot.id!!)
            ?: throw BusinessException(ErrorCode.PASS_NOT_FOUND)

        if (!pass.isOrderable(LocalDateTime.now(clock))) {
            throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE)
        }

        return pass
    }

    private fun getOrCreateCustomerEntrySession(
        table: StoreTable,
        activeSlot: StoreTimeSlot,
        pass: Pass,
        now: LocalDateTime,
    ): TableSession {
        val tableId = table.id!!
        val existing = tableSessionRepository.findSimpleActiveSessionByTableId(tableId)

        if (existing != null) {
            if (canUseForCustomerEntry(existing, activeSlot, now)) {
                if (table.status != StoreTableStatus.OCCUPIED) {
                    table.status = StoreTableStatus.OCCUPIED
                }
                return existing
            }

            existing.close(now)
        }

        table.status = StoreTableStatus.OCCUPIED

        return tableSessionRepository.save(
            TableSession(
                table = table,
                timeSlot = activeSlot,
                status = SessionStatus.ACTIVE,
                startedAt = now,
                expiresAt = pass.expiresAt ?: now.plusMinutes(table.store.timeLimit.toLong()),
            )
        )
    }

    private fun canUseForCustomerEntry(
        session: TableSession,
        activeSlot: StoreTimeSlot,
        now: LocalDateTime,
    ): Boolean {
        if (session.status != SessionStatus.ACTIVE) return false
        if (session.timeSlot.id != activeSlot.id) return false
        if (session.expiresAt == null) {
            refreshSessionExpiresAt(session)
        }

        return !sessionTimeResolver.resolve(session, now).timeOver
    }

    private fun ensureCanEnterTable(pass: Pass, targetTableId: UUID) {
        val sessionParticipant = sessionParticipantRepository.findByPassId(pass.id!!) ?: return
        val currentSession = sessionParticipant.session
        if (currentSession.table.id == targetTableId) return

        val hasOpenOrders = orderRepository.existsBySessionIdAndStatuses(
            currentSession.id!!,
            OPEN_ORDER_STATUSES
        )
        if (hasOpenOrders) {
            throw BusinessException(ErrorCode.SESSION_HAS_OPEN_ORDERS)
        }
    }

    fun tryCloseSessionIfEmpty(session: TableSession) {
        if (session.status !in LIVE_SESSION_STATUSES) return

        val hasParticipants = sessionParticipantRepository.existsBySessionId(session.id!!)
        val hasOpenOrders = orderRepository.existsBySessionIdAndStatuses(
            session.id!!,
            OPEN_ORDER_STATUSES
        )

        if (!hasParticipants && !hasOpenOrders) {
            session.close(LocalDateTime.now(clock))
            val table = session.table
            val stillActive = tableSessionRepository.findActiveSessionByTableId(table.id!!) != null
            if (!stillActive) {
                table.clear()
            }
        }
    }

    @Transactional
    fun clearTable(storeId: UUID, tableId: UUID, expectedSessionId: UUID): TableClearResponse {
        // 1. 엔티티 조회 및 검증
        val table = storeTableService.getTable(tableId)
        storeTableService.validateTableBelongsToStore(table, storeId)

        val activeSession = findActiveSessionOrNull(table.id!!)
            ?: throw BusinessException(ErrorCode.ACTIVE_SESSION_NOT_FOUND)

        if (activeSession.id != expectedSessionId) {
            throw BusinessException(ErrorCode.SESSION_CHANGED)
        }

        val hasOpenOrders = orderRepository.existsBySessionIdAndStatuses(
            activeSession.id!!,
            OPEN_ORDER_STATUSES
        )
        if (hasOpenOrders) {
            throw BusinessException(ErrorCode.TABLE_CLEAR_NOT_ALLOWED_WITH_OPEN_ORDERS)
        }

        // 2. 비즈니스 로직 실행
        activeSession.close(LocalDateTime.now(clock))
        table.clear()

        eventPublisher.publishEvent(tableSummaryEventFactory.create(table.id!!))

        // 3. DTO 직접 반환
        return TableClearResponse(
            tableId = table.id!!,
            tableNumber = table.tableNumber,
            status = table.status.name,
            closedSessionId = activeSession.id,
        )
    }

    @Transactional
    fun mergeTables(storeId: UUID, sourceTableId: UUID, targetTableId: UUID): TableMergeResponse {
        // 1. 엔티티 조회 및 검증
        val sourceTable = storeTableService.getTable(sourceTableId)
        val targetTable = storeTableService.getTable(targetTableId)

        storeTableService.validateTableBelongsToStore(sourceTable, storeId)
        storeTableService.validateTableBelongsToStore(targetTable, storeId)

        val sourceSession = findActiveSession(sourceTableId)
        require(sourceSession.status in LIVE_SESSION_STATUSES) { "source session이 종료되지 않은 상태가 아닙니다." }

        val targetSession = findActiveSessionOrNull(targetTable.id!!)
            ?: getOrCreateActiveSession(targetTable.id!!)
        require(sourceSession.id != targetSession.id) { "같은 session으로는 merge 할 수 없습니다." }

        // 2. 비즈니스 로직 실행
        val sourceExpiresAtBeforeMerge = resolveSessionExpiresAt(sourceSession)
        val targetExpiresAtBeforeMerge = resolveSessionExpiresAt(targetSession)

        moveParticipantsToTarget(
            sourceSession = sourceSession,
            targetSession = targetSession,
        )

        val reassignableOrders = orderRepository.findBySessionIdAndStatuses(
            sourceSession.id!!,
            OPEN_ORDER_STATUSES
        )

        reassignableOrders.forEach { order ->
            order.reassignTo(targetSession)
        }

        refreshSessionExpiresAt(sourceSession)
        refreshSessionExpiresAt(
            session = targetSession,
            additionalExpiresAt = listOf(sourceExpiresAtBeforeMerge, targetExpiresAtBeforeMerge),
        )

        if (targetTable.status == StoreTableStatus.VACANT) {
            targetTable.occupy()
        }

        closeMergedSourceSessionIfPossible(sourceSession)

        val sourceStillActive = tableSessionRepository.findActiveSessionByTableId(sourceTable.id!!) != null
        if (!sourceStillActive) {
            sourceTable.clear()
        }

        // 3. 이벤트 발행
        val movedOrderIds = reassignableOrders.mapNotNull { it.id }
        if (movedOrderIds.isNotEmpty()) {
            eventPublisher.publishEvent(
                OrdersReassignedToSessionEvent(
                    storeId = storeId,
                    sourceSessionId = sourceSession.id!!,
                    targetSessionId = targetSession.id!!,
                    sourceTableId = sourceTable.id!!,
                    targetTableId = targetTable.id!!,
                    orderIds = movedOrderIds,
                    sourceTableNumber = sourceTable.tableNumber,
                    targetTableNumber = targetTable.tableNumber,
                )
            )
        }

        eventPublisher.publishEvent(tableSummaryEventFactory.create(sourceTable.id!!))
        eventPublisher.publishEvent(tableSummaryEventFactory.create(targetTable.id!!))

        // 4. DTO 직접 반환
        return TableMergeResponse(
            mergedSessionId = targetSession.id!!,
            sourceTableId = sourceTable.id!!,
            targetTableId = targetTable.id!!,
            targetTableStatus = targetTable.status.name,
        )
    }

    private fun moveParticipantsToTarget(
        sourceSession: TableSession,
        targetSession: TableSession,
    ) {
        val sourceParticipants = sessionParticipantRepository.findAllBySessionId(sourceSession.id!!)

        sourceParticipants.forEach { participant ->
            val exists = sessionParticipantRepository.findBySessionIdAndPassId(
                targetSession.id!!,
                participant.pass.id!!
            )

            if (exists == null) {
                participant.moveTo(targetSession)
            }
        }
    }

    private fun closeMergedSourceSessionIfPossible(sourceSession: TableSession) {
        if (sourceSession.status !in LIVE_SESSION_STATUSES) return

        val hasParticipants = sessionParticipantRepository.existsBySessionId(sourceSession.id!!)
        val hasOpenOrders = orderRepository.existsBySessionIdAndStatuses(
            sourceSession.id!!,
            OPEN_ORDER_STATUSES
        )

        if (hasParticipants) {
            throw BusinessException(ErrorCode.SESSION_INVALID_STATE_IN_MERGE)
        }

        if (hasOpenOrders) {
            throw BusinessException(ErrorCode.SESSION_INVALID_STATE_IN_MERGE)
        }

        sourceSession.close(LocalDateTime.now(clock))
    }

    private fun leaveCurrentSession(pass: Pass) {
        val sessionParticipant = sessionParticipantRepository.findByPassId(pass.id!!) ?: return
        val session = sessionParticipant.session
        val tableId = session.table.id!!

        sessionParticipantRepository.delete(sessionParticipant)
        refreshSessionExpiresAt(session)
        tryCloseSessionIfEmpty(session)
        publishTableSummary(tableId)
    }

    private fun refreshSessionExpiresAt(
        session: TableSession,
        additionalExpiresAt: List<LocalDateTime> = emptyList(),
    ) {
        session.expiresAt = resolveSessionExpiresAt(session, additionalExpiresAt)
    }

    private fun resolveSessionExpiresAt(
        session: TableSession,
        additionalExpiresAt: List<LocalDateTime> = emptyList(),
    ): LocalDateTime {
        val participants = sessionParticipantRepository.findAllBySessionId(session.id!!)
        val sessionDefaultExpiresAt = session.startedAt.plusMinutes(session.table.store.timeLimit.toLong())
        val participantExpiresAt = participants.mapNotNull { it.pass.expiresAt }

        return (participantExpiresAt + additionalExpiresAt)
            .maxOrNull()
            ?: sessionDefaultExpiresAt
    }

    private fun publishTableSummary(tableId: UUID) {
        eventPublisher.publishEvent(tableSummaryEventFactory.create(tableId))
    }

}
