package com.ournight.api_server.domain.session.service

import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.user.model.User
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class SessionTimeResolverTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 5, 12, 11, 0)
    private val clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    private val resolver = SessionTimeResolver(clock)

    @Test
    fun `participant pass expiration has priority over session expiration`() {
        val session = fixtureSession(
            startedAt = now.minusMinutes(20),
            sessionExpiresAt = now.plusMinutes(90),
        )
        addParticipant(session, expiresAt = now.plusMinutes(30))

        val snapshot = resolver.resolve(session, now)

        assertThat(snapshot.expiresAt).isEqualTo(now.plusMinutes(30))
        assertThat(snapshot.remainingMinutes).isEqualTo(30)
        assertThat(snapshot.timeOver).isFalse()
    }

    @Test
    fun `session expiration falls back to default time limit when no pass or explicit expiration exists`() {
        val session = fixtureSession(
            startedAt = now.minusMinutes(40),
            sessionExpiresAt = null,
            storeTimeLimitMinutes = 120,
        )

        val snapshot = resolver.resolve(session, now)

        assertThat(snapshot.expiresAt).isEqualTo(session.startedAt.plusMinutes(120))
        assertThat(snapshot.remainingMinutes).isEqualTo(80)
        assertThat(snapshot.timeOver).isFalse()
    }

    @Test
    fun `remaining minutes can be zero before time slot ends`() {
        val session = fixtureSession(
            startedAt = now.minusMinutes(130),
            sessionExpiresAt = now.minusMinutes(1),
            status = SessionStatus.ACTIVE,
        )

        val snapshot = resolver.resolve(session, now)

        assertThat(snapshot.remainingMinutes).isZero()
        assertThat(snapshot.timeOver).isFalse()
    }

    @Test
    fun `active session is dynamically treated as time over after time slot ends`() {
        val session = fixtureSession(
            startedAt = now.minusMinutes(130),
            sessionExpiresAt = now.plusMinutes(30),
            status = SessionStatus.ACTIVE,
            slotEndTime = now.minusMinutes(1),
        )

        val snapshot = resolver.resolve(session, now)

        assertThat(snapshot.timeOver).isTrue()
    }

    private fun fixtureSession(
        startedAt: LocalDateTime,
        sessionExpiresAt: LocalDateTime?,
        storeTimeLimitMinutes: Int = 120,
        status: SessionStatus = SessionStatus.ACTIVE,
        slotEndTime: LocalDateTime = now.plusHours(2),
    ): TableSession {
        val storeId = UUID.randomUUID()
        val host = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "host")
        val store = Store(
            id = storeId,
            name = "store",
            type = StoreType.FESTIVAL,
            host = host,
            timeLimit = storeTimeLimitMinutes,
        )
        val slot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = store,
            startTime = now.minusHours(2),
            endTime = slotEndTime,
        )
        val table = StoreTable(
            id = UUID.randomUUID(),
            store = store,
            tableNumber = 1,
        )
        return TableSession(
            id = UUID.randomUUID(),
            table = table,
            timeSlot = slot,
            status = status,
            startedAt = startedAt,
            expiresAt = sessionExpiresAt,
        )
    }

    private fun addParticipant(session: TableSession, expiresAt: LocalDateTime) {
        val user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "guest")
        val pass = Pass(
            id = UUID.randomUUID(),
            user = user,
            timeSlot = session.timeSlot,
            status = PassStatus.ACTIVATED,
            activatedAt = now.minusMinutes(10),
            expiresAt = expiresAt,
        )
        val participant = SessionParticipant(
            id = UUID.randomUUID(),
            session = session,
            pass = pass,
        )
        session.addParticipant(participant)
    }
}
