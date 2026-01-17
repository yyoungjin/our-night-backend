package com.ournight.api_server.api.host.controller

import com.ournight.api_server.api.host.dto.CallOptionSaveRequest
import com.ournight.api_server.api.host.dto.HallCallRequestResponse
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/host/stores/{storeId}/calls")
class HostCallController {
    // 해당 매장의 호출 옵션 설정 등록
    @PostMapping("/options")
    fun createCallOption(
        @RequestBody request: CallOptionSaveRequest
    ): ResponseEntity<Unit> {
        // host 권한 확인 및 저장 로직
        return ResponseEntity.ok().build()
    }

    // 현재 들어와 있는 모든 호출 목록 조회
    @GetMapping("/requests")
    fun getActiveCallRequests(): ResponseEntity<List<HallCallRequestResponse>> {
        return ResponseEntity.ok(emptyList())
    }
}