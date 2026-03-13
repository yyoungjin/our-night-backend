package com.ournight.api_server.api.host.controller

import com.ournight.api_server.api.host.dto.IssueActionRequest
import com.ournight.api_server.api.host.dto.IssueCaseSummaryResponse
import com.ournight.api_server.domain.order.service.IssueService
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/host/stores/{storeId}/issues")
class HostIssueController(
    private val IssueService: IssueService,
) {

    @PostMapping("/{issueId}/actions")
    fun actOnIssue(
        @PathVariable("storeId") storeId: UUID,
        @PathVariable("issueId") issueId: UUID,
        @Valid @RequestBody request: IssueActionRequest,
    ): IssueCaseSummaryResponse {
        return IssueService.actOnIssue(
            storeId = storeId,
            issueId = issueId,
            request = request
        )
    }

    @GetMapping("/active")
    fun getActiveIssues(
        @PathVariable("storeId") storeId: UUID,
    ): List<IssueCaseSummaryResponse> {
        return IssueService.getActiveIssues(storeId)
    }

    @GetMapping("/history")
    fun getHistoricalIssues(
        @PathVariable("storeId") storeId: UUID,
    ): List<IssueCaseSummaryResponse> {
        return IssueService.getHistoricalIssues(storeId)
    }

}