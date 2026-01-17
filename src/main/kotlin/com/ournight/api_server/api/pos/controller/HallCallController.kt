package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.host.dto.CallOptionSaveRequest
import com.ournight.api_server.api.host.dto.HallCallRequestResponse
import com.ournight.api_server.domain.call.service.CallService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall/calls")
class HallCallController(
    val callService: CallService
) {
    // 직원이 호출을 인지함
    @PatchMapping("/{requestId}/accept")
    fun acceptCall(@PathVariable requestId: UUID): ResponseEntity<Unit> {
        callService.acceptCall(requestId)
        return ResponseEntity.noContent().build()
    }

    // 직원이 서비스 완료 처리
    @PatchMapping("/{requestId}/complete")
    fun completeCall(@PathVariable requestId: UUID): ResponseEntity<Unit> {
        callService.completeCall(requestId)
        return ResponseEntity.noContent().build()
    }
}