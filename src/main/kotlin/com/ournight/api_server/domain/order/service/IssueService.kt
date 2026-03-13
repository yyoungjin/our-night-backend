package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.host.dto.HostIssueActionType
import com.ournight.api_server.api.host.dto.IssueActionRequest
import com.ournight.api_server.api.host.dto.IssueCaseSummaryResponse
import com.ournight.api_server.api.host.dto.toSummaryResponse
import com.ournight.api_server.domain.order.model.IssueCaseStatus
import com.ournight.api_server.domain.order.repository.IssueCaseRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class IssueService(
    private val issueCaseRepository: IssueCaseRepository,
) {
    @Transactional
    fun actOnIssue(
        storeId: UUID,
        issueId: UUID,
        request: IssueActionRequest,
    ): IssueCaseSummaryResponse {
        val issueCase = issueCaseRepository.findByIdAndStoreId(storeId, issueId)
            ?: throw EntityNotFoundException("Issue case not found. issueId=$issueId, storeId=$storeId")

        when (request.actionType) {
            HostIssueActionType.EXECUTE -> issueCase.execute(request.memo)
            HostIssueActionType.REJECT -> issueCase.reject(request.memo)
            HostIssueActionType.NOTE -> issueCase.addNote(request.memo)
        }

        return issueCase.toSummaryResponse()
    }

    @Transactional(readOnly = true)
    fun getActiveIssues(storeId: UUID): List<IssueCaseSummaryResponse> {
        return issueCaseRepository.findAllByStoreIdAndStatus(storeId, IssueCaseStatus.OPEN)
            .map { it.toSummaryResponse() }
    }

    @Transactional(readOnly = true)
    fun getHistoricalIssues(storeId: UUID): List<IssueCaseSummaryResponse> {
        return issueCaseRepository.findAllByStoreIdAndStatusNot(storeId, IssueCaseStatus.OPEN)
            .map { it.toSummaryResponse() }
    }
}