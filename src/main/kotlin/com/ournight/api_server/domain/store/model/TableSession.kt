package com.ournight.api_server.domain.store.model

import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.user.model.User
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "table_session")
class TableSession(
    @Id
    val sessionId: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "table_id", nullable = false)
    val table: StoreTable,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: TableSessionStatus = TableSessionStatus.ACTIVE,

    @Column(nullable = false)
    val activatedAt: Instant = Instant.now(),

    val expiresAt: Instant? = null,
)

enum class TableSessionStatus{
    ACTIVE,
    CLOSED
}

@Entity
@Table(name = "table_session_participant")
class TableSessionParticipant(
    @Id
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    val session: TableSession,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(nullable = false)
    val joinedAt: Instant = Instant.now(),
)