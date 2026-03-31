package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.order.model.Issue
import jakarta.validation.constraints.NotNull
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

data class IssueSummaryResponse(
    val issueId: UUID,
    val orderId: UUID,
    val orderItemId: UUID?,
    val refundAmount: BigDecimal,
    val tableNumber: Int,
    val menuSummary: String,
    val reasonType: String,
    val kind: String,
    val status: String,
    val openedAt: LocalDateTime,
    val closedAt: LocalDateTime?
)

data class IssueActionRequest(
    @field:NotNull
    val actionType: HostIssueActionType,
)

enum class HostIssueActionType {
    EXECUTE,
    REJECT,
    // ADJUSTMENT, // 일부 금액만 환불 등 특이케이스
}

fun Issue.toSummaryResponse(): IssueSummaryResponse {
    return IssueSummaryResponse(
        issueId = requireNotNull(id),
        orderId = orderId,
        orderItemId = orderItemId,
        refundAmount = refundAmount(),
        tableNumber = tableNumberSnapshot,
        menuSummary = menuSummarySnapshot,
        reasonType = reasonType.name,
        kind = kind.name,
        status = status.name,
        openedAt = openedAt,
        closedAt = closedAt,
    )
}