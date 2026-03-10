package com.ournight.api_server.domain.session.model

import com.ournight.api_server.domain.store.domain.StoreTable
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "table_sessions")
class TableSession(

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", columnDefinition = "UUID")
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_table_id", nullable = false, columnDefinition = "UUID")
    var table: StoreTable,

    @Column(name = "session_seq", nullable = false)
    val sessionSeq: Int,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    var status: SessionStatus = SessionStatus.ACTIVE,

    @Column(name = "started_at", nullable = false, updatable = false)
    @CreationTimestamp
    val startedAt: LocalDateTime? = null,

    @Column(name = "ended_at")
    var endedAt: LocalDateTime? = null,

    @Column(name = "merged_into_session_id", columnDefinition = "UUID")
    var mergedIntoSessionId: UUID? = null,

    @OneToMany(
        mappedBy = "session",
        cascade = [CascadeType.ALL],
        orphanRemoval = true
    )
    val participants: MutableSet<SessionParticipant> = mutableSetOf(),

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    val createdAt: LocalDateTime? = null,

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    var updatedAt: LocalDateTime? = null,
) {

    fun close() {
        require(status == SessionStatus.ACTIVE) { "이미 종료된 session 입니다." }
        status = SessionStatus.CLOSED
        endedAt = LocalDateTime.now()
    }

    fun closeByMerge(mergedIntoSessionId: UUID?) {
        require(status == SessionStatus.ACTIVE) { "이미 종료된 session 입니다." }
        status = SessionStatus.CLOSED_BY_MERGE
        endedAt = LocalDateTime.now()
        this.mergedIntoSessionId = mergedIntoSessionId
    }

    fun moveTo(targetTable: StoreTable) {
        require(status == SessionStatus.ACTIVE) { "ACTIVE session만 이동할 수 있습니다." }
        this.table = targetTable
    }

    fun addParticipant(participant: SessionParticipant) {
        participants.add(participant)
    }
}
