package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.host.dto.IssueSummaryResponse
import com.ournight.api_server.domain.order.service.IssueService
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/refunds")
class PosRefundController(
    private val issueService: IssueService,
) {

    @GetMapping("/active")
    fun getActiveIssues(
        @PathVariable("storeId") storeId: UUID,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDate: LocalDate,
    ): List<IssueSummaryResponse> {
        return issueService.getActiveIssues(storeId, startDate)
    }

    @GetMapping("/history")
    fun getHistoricalIssues(
        @PathVariable("storeId") storeId: UUID,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDate: LocalDate,
    ): List<IssueSummaryResponse> {
        return issueService.getHistoryIssues(storeId, startDate)
    }
}