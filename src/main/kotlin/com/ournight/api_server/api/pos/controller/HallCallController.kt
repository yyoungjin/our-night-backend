package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.host.dto.HallCallRequestResponse
import com.ournight.api_server.domain.call.service.CallService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall/calls")
class HallCallController(
    val callService: CallService
) {

    // 직원이 호출을 인지함
    @PatchMapping("/{callRequestId}/accept")
    fun acceptCall(
        @PathVariable callRequestId: UUID
    ): ResponseEntity<Unit> {
        callService.acceptCall(callRequestId)
        return ResponseEntity.noContent().build()
    }

    // 직원이 서비스 완료 처리
    @PatchMapping("/{callRequestId}/complete")
    fun completeCall(
        @PathVariable callRequestId: UUID
    ): ResponseEntity<Unit> {
        callService.completeCall(callRequestId)
        return ResponseEntity.noContent().build()
    }

    // ---- 운영시 ----
    // 현재 들어와 있는 모든 호출 목록 조회
    @GetMapping()
    fun getActiveCallRequests(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<HallCallRequestResponse>> {
        val result = callService.getActiveCallRequests(storeId)
        return ResponseEntity.ok(result)
    }

}