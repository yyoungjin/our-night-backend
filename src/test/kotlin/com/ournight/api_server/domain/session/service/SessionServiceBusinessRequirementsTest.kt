package com.ournight.api_server.domain.session.service

import com.ournight.api_server.domain.notification.service.TableSummaryEventFactory
import com.ournight.api_server.domain.order.model.CartItem
import com.ournight.api_server.domain.order.model.CartMeta
import com.ournight.api_server.domain.order.model.CartSnapshot
import com.ournight.api_server.domain.order.repository.CartRedisRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional
import java.util.UUID
import kotlin.test.assertFailsWith

class SessionServiceBusinessRequirementsTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 5, 12, 11, 0)
    private val clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    private val sessionTimeResolver = SessionTimeResolver(clock)

    @Test
    fun `scanning a table QR attaches the current pass to that table session`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val sessionParticipantRepository = mock(SessionParticipantRepository::class.java)
        val storeTableRepository = mock(StoreTableRepository::class.java)
        val storeTableService = mock(StoreTableService::class.java)
        val passRepository = mock(PassRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val savedSessionId = UUID.randomUUID()
        var savedSession: TableSession? = null
        var savedParticipant: SessionParticipant? = null

        `when`(storeTableService.getTableForUpdate(fixture.table.id!!)).thenReturn(fixture.table)
        `when`(storeTableRepository.findByIdForUpdate(fixture.table.id!!)).thenReturn(fixture.table)
        `when`(storeTableRepository.findById(fixture.table.id!!)).thenReturn(Optional.of(fixture.table))
        `when`(tableSessionRepository.findSimpleActiveSessionByTableId(fixture.table.id!!)).thenReturn(null)
        `when`(tableSessionRepository.save(ArgumentMatchers.any(TableSession::class.java)))
            .thenAnswer { invocation ->
                val session = invocation.getArgument<TableSession>(0)
                TableSession(
                    id = savedSessionId,
                    table = session.table,
                    timeSlot = session.timeSlot,
                    status = session.status,
                    startedAt = session.startedAt,
                    expiresAt = session.expiresAt,
                ).also { savedSession = it }
            }
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.slot.id!!))
            .thenReturn(fixture.pass)
        `when`(sessionParticipantRepository.findByPassId(fixture.pass.id!!)).thenReturn(null)
        `when`(sessionParticipantRepository.save(ArgumentMatchers.any(SessionParticipant::class.java)))
            .thenAnswer { invocation ->
                invocation.getArgument<SessionParticipant>(0).also { savedParticipant = it }
            }
        `when`(sessionParticipantRepository.findAllBySessionId(savedSessionId))
            .thenAnswer { listOfNotNull(savedParticipant) }
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.table.id!!))
            .thenAnswer { savedSession }
        `when`(orderRepository.findBySessionIds(ArgumentMatchers.anyList())).thenReturn(emptyList())

        val service = sessionService(
            tableSessionRepository = tableSessionRepository,
            sessionParticipantRepository = sessionParticipantRepository,
            passRepository = passRepository,
            storeTableService = storeTableService,
            storeTableRepository = storeTableRepository,
            orderRepository = orderRepository,
            slot = fixture.slot,
        )

        service.enterByQr(fixture.table.id!!, fixture.user.id!!)

        assertThat(savedParticipant).isNotNull
        assertThat(savedParticipant!!.pass.id).isEqualTo(fixture.pass.id)
        assertThat(savedParticipant!!.session.id).isEqualTo(savedSession!!.id)
        assertThat(savedParticipant!!.session.table.id).isEqualTo(fixture.table.id)
    }

    @Test
    fun `qr entry closes and replaces an orderless active table session from another time slot`() {
        val fixture = fixture()
        val previousSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = fixture.store,
            startTime = now.minusHours(4),
            endTime = now.minusHours(2),
        )
        val existingSession = tableSession(
            table = fixture.table,
            slot = previousSlot,
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        var savedSession: TableSession? = null
        `when`(tableSessionRepository.save(ArgumentMatchers.any(TableSession::class.java)))
            .thenAnswer { invocation ->
                val session = invocation.getArgument<TableSession>(0)
                TableSession(
                    id = UUID.randomUUID(),
                    table = session.table,
                    timeSlot = session.timeSlot,
                    status = session.status,
                    startedAt = session.startedAt,
                    expiresAt = session.expiresAt,
                ).also { savedSession = it }
            }
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            existingTableSession = existingSession,
        )

        service.enterByQr(fixture.table.id!!, fixture.user.id!!)

        assertThat(existingSession.status).isEqualTo(SessionStatus.CLOSED)
        assertThat(savedSession).isNotNull
        assertThat(savedSession!!.status).isEqualTo(SessionStatus.ACTIVE)
    }

    @Test
    fun `qr entry closes and replaces an orderless time over active table session`() {
        val fixture = fixture()
        val endedSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = fixture.store,
            startTime = now.minusHours(2),
            endTime = now.minusMinutes(1),
        )
        val existingSession = tableSession(
            table = fixture.table,
            slot = endedSlot,
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        var savedSession: TableSession? = null
        `when`(tableSessionRepository.save(ArgumentMatchers.any(TableSession::class.java)))
            .thenAnswer { invocation ->
                val session = invocation.getArgument<TableSession>(0)
                TableSession(
                    id = UUID.randomUUID(),
                    table = session.table,
                    timeSlot = session.timeSlot,
                    status = session.status,
                    startedAt = session.startedAt,
                    expiresAt = session.expiresAt,
                ).also { savedSession = it }
            }
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            existingTableSession = existingSession,
        )

        service.enterByQr(fixture.table.id!!, fixture.user.id!!)

        assertThat(existingSession.status).isEqualTo(SessionStatus.CLOSED)
        assertThat(savedSession).isNotNull
        assertThat(savedSession!!.status).isEqualTo(SessionStatus.ACTIVE)
    }

    @Test
    fun `qr entry moves the pass to the scanned table without closing the previous session`() {
        val fixture = fixture()
        val otherTable = StoreTable(
            id = UUID.randomUUID(),
            store = fixture.store,
            tableNumber = 2,
            status = StoreTableStatus.OCCUPIED,
        )
        val otherSession = tableSession(
            table = otherTable,
            slot = fixture.slot,
            expiresAt = now.plusMinutes(60),
        )
        val existingParticipant = participant(otherSession, fixture.pass)
        val targetSession = tableSession(
            table = fixture.table,
            slot = fixture.slot,
            expiresAt = now.plusMinutes(30),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        `when`(
            orderRepository.existsBySessionIdAndStatuses(
                otherSession.id!!,
                setOf(
                    com.ournight.api_server.domain.order.model.OrderStatus.PAYMENT_REQUESTED,
                    com.ournight.api_server.domain.order.model.OrderStatus.PENDING_PAYMENT,
                    com.ournight.api_server.domain.order.model.OrderStatus.CONFIRMED,
                )
            )
        ).thenReturn(true)
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            orderRepository = orderRepository,
            existingParticipant = existingParticipant,
            existingTableSession = targetSession,
        )

        service.enterByQr(fixture.table.id!!, fixture.user.id!!)

        assertThat(existingParticipant.session.id).isEqualTo(targetSession.id)
        assertThat(otherSession.status).isEqualTo(SessionStatus.ACTIVE)
        assertThat(targetSession.status).isEqualTo(SessionStatus.ACTIVE)
        verify(tableSessionRepository, never()).save(ArgumentMatchers.any(TableSession::class.java))
    }

    @Test
    fun `qr entry creates a target session for a moved pass without closing the previous session`() {
        val fixture = fixture()
        val otherTable = StoreTable(
            id = UUID.randomUUID(),
            store = fixture.store,
            tableNumber = 2,
            status = StoreTableStatus.OCCUPIED,
        )
        val otherSession = tableSession(
            table = otherTable,
            slot = fixture.slot,
            expiresAt = now.plusMinutes(60),
        )
        val existingParticipant = participant(otherSession, fixture.pass)
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        var savedSession: TableSession? = null
        `when`(tableSessionRepository.save(ArgumentMatchers.any(TableSession::class.java)))
            .thenAnswer { invocation ->
                val session = invocation.getArgument<TableSession>(0)
                TableSession(
                    id = UUID.randomUUID(),
                    table = session.table,
                    timeSlot = session.timeSlot,
                    status = session.status,
                    startedAt = session.startedAt,
                    expiresAt = session.expiresAt,
                ).also { savedSession = it }
            }
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            existingParticipant = existingParticipant,
        )

        service.enterByQr(fixture.table.id!!, fixture.user.id!!)

        assertThat(savedSession).isNotNull
        assertThat(existingParticipant.session.id).isEqualTo(savedSession!!.id)
        assertThat(existingParticipant.session.table.id).isEqualTo(fixture.table.id)
        assertThat(otherSession.status).isEqualTo(SessionStatus.ACTIVE)
    }

    @Test
    fun `qr entry closes an incompatible orderless active table session with remaining participants`() {
        val fixture = fixture()
        val previousSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = fixture.store,
            startTime = now.minusHours(4),
            endTime = now.minusHours(2),
        )
        val existingSession = tableSession(
            table = fixture.table,
            slot = previousSlot,
            expiresAt = now.plusMinutes(60),
        )
        existingSession.addParticipant(
            participant(
                session = existingSession,
                pass = pass(
                    user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "remaining"),
                    slot = previousSlot,
                    expiresAt = now.plusMinutes(60),
                )
            )
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        var savedSession: TableSession? = null
        `when`(tableSessionRepository.save(ArgumentMatchers.any(TableSession::class.java)))
            .thenAnswer { invocation ->
                val session = invocation.getArgument<TableSession>(0)
                TableSession(
                    id = UUID.randomUUID(),
                    table = session.table,
                    timeSlot = session.timeSlot,
                    status = session.status,
                    startedAt = session.startedAt,
                    expiresAt = session.expiresAt,
                ).also { savedSession = it }
            }
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            existingTableSession = existingSession,
        )

        service.enterByQr(fixture.table.id!!, fixture.user.id!!)

        assertThat(existingSession.status).isEqualTo(SessionStatus.CLOSED)
        assertThat(existingSession.participants).hasSize(1)
        assertThat(savedSession).isNotNull
        assertThat(savedSession!!.status).isEqualTo(SessionStatus.ACTIVE)
    }

    @Test
    fun `qr entry does not close an incompatible active table session with open orders`() {
        val fixture = fixture()
        val previousSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = fixture.store,
            startTime = now.minusHours(4),
            endTime = now.minusHours(2),
        )
        val existingSession = tableSession(
            table = fixture.table,
            slot = previousSlot,
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            orderRepository = orderRepository,
            existingTableSession = existingSession,
        )
        `when`(
            orderRepository.existsBySessionId(existingSession.id!!)
        ).thenReturn(true)

        val exception = assertFailsWith<BusinessException> {
            service.enterByQr(fixture.table.id!!, fixture.user.id!!)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.SESSION_REQUIRES_CLEAR)
        assertThat(existingSession.status).isEqualTo(SessionStatus.ACTIVE)
        verify(tableSessionRepository, never()).save(ArgumentMatchers.any(TableSession::class.java))
    }

    @Test
    fun `qr entry does not close an incompatible active table session with cart items`() {
        val fixture = fixture()
        val previousSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = fixture.store,
            startTime = now.minusHours(4),
            endTime = now.minusHours(2),
        )
        val existingSession = tableSession(
            table = fixture.table,
            slot = previousSlot,
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val cartRedisRepository = mock(CartRedisRepository::class.java)
        val service = qrEntryService(
            fixture = fixture,
            tableSessionRepository = tableSessionRepository,
            cartRedisRepository = cartRedisRepository,
            existingTableSession = existingSession,
        )
        `when`(cartRedisRepository.getSnapshotAtomic(fixture.table.id!!))
            .thenReturn(cartSnapshotWithItem())

        val exception = assertFailsWith<BusinessException> {
            service.enterByQr(fixture.table.id!!, fixture.user.id!!)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.SESSION_REQUIRES_CLEAR)
        assertThat(existingSession.status).isEqualTo(SessionStatus.ACTIVE)
        verify(tableSessionRepository, never()).save(ArgumentMatchers.any(TableSession::class.java))
    }

    @Test
    fun `session expiration is recalculated when participants change`() {
        val fixture = fixture()
        val session = TableSession(
            id = UUID.randomUUID(),
            table = fixture.table,
            timeSlot = fixture.slot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusMinutes(20),
            expiresAt = now.plusMinutes(30),
        )
        val existingParticipant = participant(
            session = session,
            pass = pass(
                user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "first"),
                slot = fixture.slot,
                expiresAt = now.plusMinutes(30),
            )
        )
        val newPass = pass(
            user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "second"),
            slot = fixture.slot,
            expiresAt = now.plusMinutes(90),
        )
        val sessionParticipantRepository = mock(SessionParticipantRepository::class.java)
        `when`(sessionParticipantRepository.findByPassId(newPass.id!!)).thenReturn(null)
        `when`(sessionParticipantRepository.findBySessionIdAndPassId(session.id!!, newPass.id!!)).thenReturn(null)
        `when`(sessionParticipantRepository.save(ArgumentMatchers.any(SessionParticipant::class.java)))
            .thenAnswer { it.getArgument<SessionParticipant>(0) }
        `when`(sessionParticipantRepository.findAllBySessionId(session.id!!))
            .thenReturn(listOf(existingParticipant, participant(session, newPass)))

        val service = sessionService(sessionParticipantRepository = sessionParticipantRepository)

        service.addParticipant(session, newPass)

        assertThat(session.expiresAt).isEqualTo(now.plusMinutes(90))
        assertThat(sessionTimeResolver.resolve(session, now).remainingMinutes).isEqualTo(90)
    }

    private fun sessionService(
        tableSessionRepository: TableSessionRepository = mock(TableSessionRepository::class.java),
        sessionParticipantRepository: SessionParticipantRepository = mock(SessionParticipantRepository::class.java),
        passRepository: PassRepository = mock(PassRepository::class.java),
        storeTableService: StoreTableService = mock(StoreTableService::class.java),
        storeTableRepository: StoreTableRepository = mock(StoreTableRepository::class.java),
        orderRepository: OrderRepository = mock(OrderRepository::class.java),
        cartRedisRepository: CartRedisRepository = mock(CartRedisRepository::class.java),
        slot: StoreTimeSlot = fixture().slot,
    ): SessionService {
        val tableSummaryEventFactory = TableSummaryEventFactory(
            storeTableRepository = storeTableRepository,
            tableSessionRepository = tableSessionRepository,
            orderRepository = orderRepository,
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        return SessionService(
            tableSessionRepository = tableSessionRepository,
            sessionParticipantRepository = sessionParticipantRepository,
            passRepository = passRepository,
            orderRepository = orderRepository,
            cartRedisRepository = cartRedisRepository,
            storeTableService = storeTableService,
            storeTimeSlotService = storeTimeSlotServiceReturning(slot),
            storeTableRepository = storeTableRepository,
            eventPublisher = mock(ApplicationEventPublisher::class.java),
            tableSummaryEventFactory = tableSummaryEventFactory,
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )
    }

    private fun qrEntryService(
        fixture: Fixture,
        tableSessionRepository: TableSessionRepository,
        orderRepository: OrderRepository = mock(OrderRepository::class.java),
        cartRedisRepository: CartRedisRepository = mock(CartRedisRepository::class.java),
        existingParticipant: SessionParticipant? = null,
        existingTableSession: TableSession? = null,
    ): SessionService {
        val sessionParticipantRepository = mock(SessionParticipantRepository::class.java)
        val storeTableRepository = mock(StoreTableRepository::class.java)
        val storeTableService = mock(StoreTableService::class.java)
        val passRepository = mock(PassRepository::class.java)

        `when`(storeTableService.getTableForUpdate(fixture.table.id!!)).thenReturn(fixture.table)
        `when`(storeTableRepository.findByIdForUpdate(fixture.table.id!!)).thenReturn(fixture.table)
        `when`(storeTableRepository.findById(fixture.table.id!!)).thenReturn(Optional.of(fixture.table))
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.slot.id!!))
            .thenReturn(fixture.pass)
        `when`(sessionParticipantRepository.findByPassId(fixture.pass.id!!)).thenReturn(existingParticipant)
        `when`(sessionParticipantRepository.save(ArgumentMatchers.any(SessionParticipant::class.java)))
            .thenAnswer { invocation ->
                invocation.getArgument<SessionParticipant>(0)
            }
        if (existingParticipant != null) {
            val previousSession = existingParticipant.session
            `when`(storeTableRepository.findById(previousSession.table.id!!))
                .thenReturn(Optional.of(previousSession.table))
            `when`(tableSessionRepository.findActiveSessionByTableId(previousSession.table.id!!))
                .thenReturn(previousSession)
            `when`(sessionParticipantRepository.findAllBySessionId(existingParticipant.session.id!!))
                .thenReturn(emptyList())
        }
        if (existingTableSession != null) {
            `when`(sessionParticipantRepository.findAllBySessionId(existingTableSession.id!!))
                .thenReturn(emptyList())
            `when`(orderRepository.existsBySessionId(existingTableSession.id!!))
                .thenReturn(false)
            `when`(cartRedisRepository.getSnapshotAtomic(fixture.table.id!!))
                .thenReturn(emptyCartSnapshot())
        }
        `when`(tableSessionRepository.findSimpleActiveSessionByTableId(fixture.table.id!!))
            .thenReturn(existingTableSession)
        `when`(orderRepository.findBySessionIds(ArgumentMatchers.anyList())).thenReturn(emptyList())

        return sessionService(
            tableSessionRepository = tableSessionRepository,
            sessionParticipantRepository = sessionParticipantRepository,
            passRepository = passRepository,
            storeTableService = storeTableService,
            storeTableRepository = storeTableRepository,
            orderRepository = orderRepository,
            cartRedisRepository = cartRedisRepository,
            slot = fixture.slot,
        )
    }

    private fun emptyCartSnapshot(): CartSnapshot {
        return CartSnapshot(
            meta = CartMeta(v = 0, locked = false, orderId = null, orderStatus = null),
            items = emptyList(),
        )
    }

    private fun cartSnapshotWithItem(menuId: UUID = UUID.randomUUID()): CartSnapshot {
        return CartSnapshot(
            meta = CartMeta(v = 1, locked = false, orderId = null, orderStatus = null),
            items = listOf(CartItem(menuId = menuId, qty = 1)),
        )
    }

    private fun tableSession(
        table: StoreTable,
        slot: StoreTimeSlot,
        expiresAt: LocalDateTime,
    ): TableSession {
        return TableSession(
            id = UUID.randomUUID(),
            table = table,
            timeSlot = slot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusMinutes(20),
            expiresAt = expiresAt,
        )
    }

    private fun storeTimeSlotServiceReturning(slot: StoreTimeSlot): StoreTimeSlotService {
        val storeTimeSlotRepository = mock(StoreTimeSlotRepository::class.java)
        `when`(
            storeTimeSlotRepository.findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                slot.store.id!!,
                now,
                now,
            )
        ).thenReturn(listOf(slot))

        return StoreTimeSlotService(
            storeTimeSlotRepository = storeTimeSlotRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            storeRepository = mock(StoreRepository::class.java),
            clock = clock,
        )
    }

    private fun fixture(): Fixture {
        val store = Store(
            id = UUID.randomUUID(),
            name = "store",
            type = StoreType.FESTIVAL,
            host = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "host"),
            timeLimit = 120,
            isActive = true,
        )
        val slot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = store,
            startTime = now.minusHours(1),
            endTime = now.plusHours(1),
        )
        val table = StoreTable(
            id = UUID.randomUUID(),
            store = store,
            tableNumber = 1,
            status = StoreTableStatus.VACANT,
        )
        val user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "guest")
        val pass = pass(user = user, slot = slot, expiresAt = now.plusMinutes(60))

        return Fixture(store, slot, table, user, pass)
    }

    private fun pass(user: User, slot: StoreTimeSlot, expiresAt: LocalDateTime): Pass {
        return Pass(
            id = UUID.randomUUID(),
            user = user,
            timeSlot = slot,
            status = PassStatus.ACTIVATED,
            activatedAt = now.minusMinutes(10),
            expiresAt = expiresAt,
        )
    }

    private fun participant(session: TableSession, pass: Pass): SessionParticipant {
        return SessionParticipant(
            id = UUID.randomUUID(),
            session = session,
            pass = pass,
            joinedAt = now.minusMinutes(10),
        )
    }

    private data class Fixture(
        val store: Store,
        val slot: StoreTimeSlot,
        val table: StoreTable,
        val user: User,
        val pass: Pass,
    )
}
