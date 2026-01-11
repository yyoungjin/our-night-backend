package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.domain.notification.service.SseNotificationService
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.UUID

@RestController
@RequestMapping("/api/notifications/pos")
class PosNotificationController(
    private val sseNotificationService: SseNotificationService
) {
    // 1. 티켓 발급 (Header Auth 필요)
    @GetMapping("/ticket")
    fun getTicket(@AuthenticationPrincipal user: UserDetails): ResponseEntity<Map<String, String>> {
        val storeId = UUID.fromString(user.username) // TODO: 수정 필요  실제로는 UserDetails에서 storeId를 추출하는 로직 필요


        val ticket = sseNotificationService.createTicket(storeId)
        return ResponseEntity.ok(mapOf("ticket" to ticket))
    }

    // 2. 구독 (Auth 불필요 -> Ticket으로 대체)
    @GetMapping("/subscribe")
    fun subscribe(
        @RequestParam ticket: String,
        @RequestHeader(value = "Last-Event-ID", required = false) lastEventId: String?
    ): SseEmitter {
        return sseNotificationService.subscribe(ticket, lastEventId)
    }
}