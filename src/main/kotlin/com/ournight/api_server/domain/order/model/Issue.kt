package com.ournight.api_server.domain.order.model

import jakarta.persistence.CascadeType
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
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

// 1) 환불 케이스: 상태를 3개로만 유지
enum class IssueCaseStatus { OPEN, RESOLVED, VOID }

// 2) 케이스 안에서 "무슨 일이 있었나"는 log로만 쌓기
enum class IssueActionType {
    REQUESTED,   // hall staff 요청
    REJECTED,    // 운영 거절
    EXECUTED,    // 실제 환불 실행(외부 결제/계좌)
    NOTE         // 메모
}

@Entity
@Table(
    name = "issue_cases",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_refund_case_order_key", columnNames = ["order_id", "client_request_id"])
    ]
)
class IssueCase(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", columnDefinition = "UUID")
    val id: UUID? = null,

    @Column(name = "order_id", nullable = false, columnDefinition = "UUID")
    val orderId: UUID,

    // null = 전체 환불 케이스
    @Column(name = "order_item_id", columnDefinition = "UUID")
    val orderItemId: UUID? = null,

    @Column(name = "amount", nullable = false)
    val amount: BigDecimal,

    // 멱등성용 키 (클라가 생성)
    @Column(name = "client_request_id", nullable = false, columnDefinition = "UUID")
    val clientRequestId: UUID,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: IssueCaseStatus = IssueCaseStatus.OPEN,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "resolved_at")
    var resolvedAt: LocalDateTime? = null,

    @OneToMany(mappedBy = "issueCase", cascade = [CascadeType.ALL], orphanRemoval = true)
    val actions: MutableList<IssueActionLog> = mutableListOf()
) {
    fun addAction(type: IssueActionType, memo: String? = null) {
        actions.add(IssueActionLog(issueCase = this, type = type, memo = memo))
    }

    fun resolve( memo: String? = null) {
        if (status != IssueCaseStatus.OPEN) return
        status = IssueCaseStatus.RESOLVED
        resolvedAt = LocalDateTime.now()
        addAction(IssueActionType.NOTE,  memo ?: "resolved")
    }

    fun void( memo: String? = null) {
        if (status == IssueCaseStatus.VOID) return
        status = IssueCaseStatus.VOID
        resolvedAt = LocalDateTime.now()
        addAction(IssueActionType.NOTE, memo ?: "void")
    }

    fun execute(memo: String? = null) {
        check(status == IssueCaseStatus.OPEN) { "Only OPEN issue can be executed." }
        status = IssueCaseStatus.RESOLVED
        resolvedAt = LocalDateTime.now()
        addAction(IssueActionType.EXECUTED, memo)
    }

    fun reject(memo: String? = null) {
        check(status == IssueCaseStatus.OPEN) { "Only OPEN issue can be rejected." }
        status = IssueCaseStatus.VOID
        resolvedAt = LocalDateTime.now()
        addAction(IssueActionType.REJECTED, memo)
    }

    fun addNote(memo: String? = null) {
        addAction(IssueActionType.NOTE, memo)
    }

}

@Entity
@Table(name = "issue_action_logs")
class IssueActionLog(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", columnDefinition = "UUID")
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "issue_case_id", nullable = false, columnDefinition = "UUID")
    val issueCase: IssueCase,

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    val type: IssueActionType,

    @Column(name = "memo", length = 500)
    val memo: String? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now()
)