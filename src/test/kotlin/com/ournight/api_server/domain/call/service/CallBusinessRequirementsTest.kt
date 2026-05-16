package com.ournight.api_server.domain.call.service

import com.ournight.api_server.api.customer.dto.CustomerCallCreateRequest
import com.ournight.api_server.domain.call.model.CallOption
import com.ournight.api_server.domain.call.model.CallRequest
import com.ournight.api_server.domain.call.repository.CallOptionRepository
import com.ournight.api_server.domain.call.repository.CallRequestRepository
import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.session.service.SessionTimeResolver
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

class CallBusinessRequirementsTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 5, 12, 11, 0)
    private val clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    private val sessionTimeResolver = SessionTimeResolver(clock)

    @Test
    fun `customer call is allowed when current slot pass and active session participant are valid`() {
        val fixture = fixture()
        fixture.session.addParticipant(
            SessionParticipant(
                id = UUID.randomUUID(),
                session = fixture.session,
                pass = fixture.pass,
                joinedAt = now.minusMinutes(10),
            )
        )
        val passRepository = mock(PassRepository::class.java)
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val callRequestRepository = mock(CallRequestRepository::class.java)
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
            .thenReturn(fixture.pass)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.table.id!!))
            .thenReturn(fixture.session)
        `when`(callRequestRepository.save(ArgumentMatchers.any(CallRequest::class.java)))
            .thenAnswer { invocation ->
                val request = invocation.getArgument<CallRequest>(0)
                CallRequest(
                    id = UUID.randomUUID(),
                    table = request.table,
                    callOption = request.callOption,
                    tableSession = request.tableSession,
                    status = request.status,
                    createdAt = request.createdAt,
                )
            }

        callService(
            fixture = fixture,
            passRepository = passRepository,
            tableSessionRepository = tableSessionRepository,
            callRequestRepository = callRequestRepository,
        ).makeCall(fixture.user.id!!, fixture.request)

        verify(callRequestRepository).save(ArgumentMatchers.any(CallRequest::class.java))
    }

    @Test
    fun `customer call is blocked when the store has no active time slot`() {
        val fixture = fixture()

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.ACTIVE_TIME_SLOT_NOT_FOUND)
    }

    @Test
    fun `customer call is blocked when multiple time slots are active for the store`() {
        val fixture = fixture()

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                storeTimeSlotService = storeTimeSlotServiceReturningSlots(
                    fixture.store,
                    listOf(
                        fixture.currentSlot,
                        StoreTimeSlot(
                            id = UUID.randomUUID(),
                            store = fixture.store,
                            startTime = now.minusMinutes(30),
                            endTime = now.plusMinutes(30),
                        )
                    )
                ),
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.MULTIPLE_ACTIVE_TIME_SLOTS)
    }

    @Test
    fun `customer call is blocked when the current slot pass is not orderable`() {
        val fixture = fixture(passStatus = PassStatus.INACTIVE, passExpiresAt = null)
        val passRepository = mock(PassRepository::class.java)
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
            .thenReturn(fixture.pass)

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                passRepository = passRepository,
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.PASS_NOT_ORDERABLE)
    }

    @Test
    fun `customer call is blocked for every non orderable pass state`() {
        val base = fixture()
        val cases = listOf(
            "inactive pass" to base.pass.copyForTest(status = PassStatus.INACTIVE, expiresAt = null),
            "expired status" to base.pass.copyForTest(status = PassStatus.EXPIRED, expiresAt = now.plusMinutes(30)),
            "activated but expired by time" to base.pass.copyForTest(
                status = PassStatus.ACTIVATED,
                expiresAt = now.minusMinutes(1),
            ),
        )

        cases.forEach { (label, pass) ->
            val fixture = fixture(passStatus = pass.status, passExpiresAt = pass.expiresAt)
            val passRepository = mock(PassRepository::class.java)
            `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
                .thenReturn(pass.copyForTest(user = fixture.user, timeSlot = fixture.currentSlot))

            val exception = assertFailsWith<BusinessException>("case=$label") {
                callService(
                    fixture = fixture,
                    passRepository = passRepository,
                ).makeCall(fixture.user.id!!, fixture.request)
            }

            assertThat(exception.errorCode).isEqualTo(ErrorCode.PASS_NOT_ORDERABLE)
        }
    }

    @Test
    fun `customer call is blocked when the active session is time over`() {
        val fixture = fixture(
            currentSlotEndTime = now.minusMinutes(1),
            sessionExpiresAt = now.plusMinutes(60),
        )
        val passRepository = mock(PassRepository::class.java)
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
            .thenReturn(fixture.pass)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.table.id!!))
            .thenReturn(fixture.session)

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                passRepository = passRepository,
                tableSessionRepository = tableSessionRepository,
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.TIMESLOT_EXPIRED)
    }

    @Test
    fun `customer call is blocked when the session is closed`() {
        val fixture = fixture(sessionStatus = SessionStatus.CLOSED, sessionExpiresAt = now.plusMinutes(60))
        val passRepository = mock(PassRepository::class.java)
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
            .thenReturn(fixture.pass)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.table.id!!))
            .thenReturn(fixture.session)

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                passRepository = passRepository,
                tableSessionRepository = tableSessionRepository,
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.TIMESLOT_EXPIRED)
    }

    @Test
    fun `customer call is blocked when the active session belongs to a previous time slot`() {
        val fixture = fixture(sessionSlot = SlotKind.OLD, sessionExpiresAt = now.plusMinutes(60))
        val passRepository = mock(PassRepository::class.java)
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
            .thenReturn(fixture.pass)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.table.id!!))
            .thenReturn(fixture.session)

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                passRepository = passRepository,
                tableSessionRepository = tableSessionRepository,
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.TIMESLOT_EXPIRED)
    }

    @Test
    fun `customer call is blocked when the current pass is not in the table session`() {
        val fixture = fixture()
        val passRepository = mock(PassRepository::class.java)
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(passRepository.findByUserIdAndTimeSlotId(fixture.user.id!!, fixture.currentSlot.id!!))
            .thenReturn(fixture.pass)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.table.id!!))
            .thenReturn(fixture.session)

        val exception = assertFailsWith<BusinessException> {
            callService(
                fixture = fixture,
                passRepository = passRepository,
                tableSessionRepository = tableSessionRepository,
            ).makeCall(fixture.user.id!!, fixture.request)
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.FORBIDDEN_USER_IN_SESSION)
    }

    private fun callService(
        fixture: Fixture,
        storeTimeSlotService: StoreTimeSlotService = storeTimeSlotServiceReturning(fixture.currentSlot),
        passRepository: PassRepository = mock(PassRepository::class.java),
        tableSessionRepository: TableSessionRepository = mock(TableSessionRepository::class.java),
        callRequestRepository: CallRequestRepository = mock(CallRequestRepository::class.java),
    ): CallService {
        val storeTableRepository = mock(StoreTableRepository::class.java)
        val callOptionRepository = mock(CallOptionRepository::class.java)
        `when`(storeTableRepository.findByIdWithStoreForUpdate(fixture.table.id!!))
            .thenReturn(fixture.table)
        `when`(callOptionRepository.findById(fixture.option.id!!))
            .thenReturn(Optional.of(fixture.option))

        return CallService(
            callOptionRepository = callOptionRepository,
            callRequestRepository = callRequestRepository,
            storeTableRepository = storeTableRepository,
            storeRepository = mock(StoreRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            passRepository = passRepository,
            storeTimeSlotService = storeTimeSlotService,
            sessionTimeResolver = sessionTimeResolver,
            eventPublisher = mock(ApplicationEventPublisher::class.java),
            clock = clock,
        )
    }

    private fun storeTimeSlotServiceReturning(slot: StoreTimeSlot): StoreTimeSlotService {
        return storeTimeSlotServiceReturningSlots(slot.store, listOf(slot))
    }

    private fun storeTimeSlotServiceReturningSlots(store: Store, slots: List<StoreTimeSlot>): StoreTimeSlotService {
        val storeTimeSlotRepository = mock(StoreTimeSlotRepository::class.java)
        `when`(
            storeTimeSlotRepository.findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                store.id!!,
                now,
                now,
            )
        ).thenReturn(slots)

        return StoreTimeSlotService(
            storeTimeSlotRepository = storeTimeSlotRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            storeRepository = mock(StoreRepository::class.java),
            clock = clock,
        )
    }

    private fun storeTimeSlotServiceWithNoActiveSlot(store: Store): StoreTimeSlotService {
        val storeTimeSlotRepository = mock(StoreTimeSlotRepository::class.java)
        `when`(
            storeTimeSlotRepository.findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                store.id!!,
                now,
                now,
            )
        ).thenReturn(emptyList())

        return StoreTimeSlotService(
            storeTimeSlotRepository = storeTimeSlotRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            storeRepository = mock(StoreRepository::class.java),
            clock = clock,
        )
    }

    private fun fixture(
        passStatus: PassStatus = PassStatus.ACTIVATED,
        passExpiresAt: LocalDateTime? = now.plusMinutes(60),
        sessionSlot: SlotKind = SlotKind.CURRENT,
        sessionStatus: SessionStatus = SessionStatus.ACTIVE,
        sessionExpiresAt: LocalDateTime = now.plusMinutes(60),
        currentSlotEndTime: LocalDateTime = now.plusHours(1),
    ): Fixture {
        val store = Store(
            id = UUID.randomUUID(),
            name = "store",
            type = StoreType.FESTIVAL,
            host = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "host"),
            timeLimit = 120,
        )
        val currentSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = store,
            startTime = now.minusHours(1),
            endTime = currentSlotEndTime,
        )
        val oldSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = store,
            startTime = now.minusHours(4),
            endTime = now.minusHours(2),
        )
        val table = StoreTable(
            id = UUID.randomUUID(),
            store = store,
            tableNumber = 1,
            status = StoreTableStatus.OCCUPIED,
        )
        val user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "guest")
        val pass = Pass(
            id = UUID.randomUUID(),
            user = user,
            timeSlot = currentSlot,
            status = passStatus,
            activatedAt = if (passStatus == PassStatus.ACTIVATED) now.minusMinutes(10) else null,
            expiresAt = passExpiresAt,
        )
        val session = TableSession(
            id = UUID.randomUUID(),
            table = table,
            timeSlot = if (sessionSlot == SlotKind.CURRENT) currentSlot else oldSlot,
            status = sessionStatus,
            startedAt = now.minusMinutes(20),
            expiresAt = sessionExpiresAt,
        )
        val option = CallOption(
            id = UUID.randomUUID(),
            store = store,
            name = "water",
            isActive = true,
        )

        return Fixture(
            store = store,
            currentSlot = currentSlot,
            table = table,
            user = user,
            pass = pass,
            session = session,
            option = option,
            request = CustomerCallCreateRequest(table.id!!, option.id!!),
        )
    }

    private enum class SlotKind {
        CURRENT,
        OLD,
    }

    private data class Fixture(
        val store: Store,
        val currentSlot: StoreTimeSlot,
        val table: StoreTable,
        val user: User,
        val pass: Pass,
        val session: TableSession,
        val option: CallOption,
        val request: CustomerCallCreateRequest,
    )

    private fun Pass.copyForTest(
        user: User = this.user,
        timeSlot: StoreTimeSlot = this.timeSlot,
        status: PassStatus = this.status,
        expiresAt: LocalDateTime? = this.expiresAt,
    ): Pass {
        return Pass(
            id = UUID.randomUUID(),
            user = user,
            timeSlot = timeSlot,
            status = status,
            activatedAt = if (status == PassStatus.ACTIVATED) now.minusMinutes(10) else this.activatedAt,
            expiresAt = expiresAt,
        )
    }
}
