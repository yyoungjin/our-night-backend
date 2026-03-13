package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.order.model.IssueCase
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID
import jakarta.validation.constraints.NotNull

data class IssueCaseSummaryResponse(
    val issueId: UUID,
    val orderId: UUID,
    val orderItemId: UUID?,
    val amount: BigDecimal,
    val status: String,
    val latestActionType: String?,
    val latestActionMemo: String?,
    val createdAt: LocalDateTime,
    val resolvedAt: LocalDateTime?
)

data class IssueActionRequest(
    @field:NotNull
    val actionType: HostIssueActionType,
    val memo: String? = null
)

enum class HostIssueActionType {
    EXECUTE,
    REJECT,
    NOTE
}

fun IssueCase.toSummaryResponse(): IssueCaseSummaryResponse {
    val latestAction = actions.maxByOrNull { it.createdAt }

    return IssueCaseSummaryResponse(
        issueId = requireNotNull(id),
        orderId = orderId,
        orderItemId = orderItemId,
        amount = amount,
        status = status.name,
        latestActionType = latestAction?.type?.name,
        latestActionMemo = latestAction?.memo,
        createdAt = createdAt,
        resolvedAt = resolvedAt
    )
}
