package com.ournight.api_server.domain.session.model

import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.user.model.User
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(
    name = "session_participants",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_session_participant_session_user",
            columnNames = ["session_id", "user_id"]
        ),
        UniqueConstraint(
            name = "uk_session_participant_pass",
            columnNames = ["pass_id"]
        )
    ]
)
class SessionParticipant(

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", columnDefinition = "UUID")
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false, columnDefinition = "UUID")
    val session: TableSession,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, columnDefinition = "UUID")
    val user: User,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pass_id", nullable = false, columnDefinition = "UUID")
    val pass: Pass,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    var status: SessionParticipantStatus = SessionParticipantStatus.ACTIVE,

    @Column(name = "joined_at", nullable = false, updatable = false)
    @CreationTimestamp
    val joinedAt: LocalDateTime? = null,

    @Column(name = "left_at")
    var leftAt: LocalDateTime? = null,

    @Column(name = "is_host", nullable = false)
    var isHost: Boolean = false,

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    val createdAt: LocalDateTime? = null,

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    var updatedAt: LocalDateTime? = null,
) {

    fun leave() {
        require(status == SessionParticipantStatus.ACTIVE) { "이미 active participant가 아닙니다." }
        this.status = SessionParticipantStatus.LEFT
        this.leftAt = LocalDateTime.now()
    }

    fun remove() {
        require(status == SessionParticipantStatus.ACTIVE) { "이미 active participant가 아닙니다." }
        this.status = SessionParticipantStatus.REMOVED
        this.leftAt = LocalDateTime.now()
    }

    fun validateOrderable(now: LocalDateTime = LocalDateTime.now()) {
        require(pass.isOrderable(now)) { "주문 가능한 pass가 아닙니다." }
    }
}