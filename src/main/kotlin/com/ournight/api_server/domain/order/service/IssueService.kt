package com.ournight.api_server.domain.order.service


import com.ournight.api_server.api.host.dto.HostIssueActionType
import com.ournight.api_server.api.host.dto.IssueActionRequest
import com.ournight.api_server.api.host.dto.IssueSummaryResponse
import com.ournight.api_server.api.host.dto.toSummaryResponse
import com.ournight.api_server.domain.order.model.IssueStatus
import com.ournight.api_server.domain.order.repository.IssueRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class IssueService(
    private val issueRepository: IssueRepository,
) {
    @Transactional(readOnly = true)
    fun getActiveIssues(storeId: UUID): List<IssueSummaryResponse> {
        return issueRepository
            .findAllByStoreIdAndStatusOrderByOpenedAtDesc(storeId, IssueStatus.OPEN)
            .map { it.toSummaryResponse() }
    }

    @Transactional(readOnly = true)
    fun getHistoryIssues(storeId: UUID): List<IssueSummaryResponse> {
        return issueRepository
            .findAllByStoreIdAndStatusInOrderByOpenedAtDesc(
                storeId,
                listOf(IssueStatus.EXECUTED, IssueStatus.REJECTED)
            )
            .map { it.toSummaryResponse() }
    }

    fun act(storeId: UUID, issueId: UUID, request: IssueActionRequest): IssueSummaryResponse {
        val issue = issueRepository.findByIdAndStoreId(issueId, storeId)
            ?: throw BusinessException(ErrorCode.ISSUE_NOT_FOUND, "이슈를 찾을 수 없습니다.")

        when (request.actionType) {
            HostIssueActionType.EXECUTE -> issue.execute()
            HostIssueActionType.REJECT -> issue.reject()
        }

        return issue.toSummaryResponse()
    }
}