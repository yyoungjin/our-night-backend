package com.ournight.api_server.api.host.controller

import com.ournight.api_server.api.host.dto.CallOptionSaveRequest
import com.ournight.api_server.api.host.dto.HallCallRequestResponse
import com.ournight.api_server.domain.call.service.CallService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/host/stores/{storeId}/calls")
class HostCallController(
    val callService: CallService
) {
    // 해당 매장의 호출 옵션 설정 등록
    @PostMapping("/options")
    fun createCallOption(
        @PathVariable storeId: UUID,
        @RequestBody request: CallOptionSaveRequest
    ): ResponseEntity<Unit> {
        callService.createCallOption(storeId, request)
        return ResponseEntity.noContent().build()
    }

    // 현재 들어와 있는 모든 호출 목록 조회
    @GetMapping
    fun getActiveCallRequests(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<HallCallRequestResponse>> {
        val result = callService.getActiveCallRequests(storeId)
        return ResponseEntity.ok(result)
    }

}