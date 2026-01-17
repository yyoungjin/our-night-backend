package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.domain.notification.service.SseNotificationService
import com.ournight.api_server.domain.user.model.User
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@RestController
@RequestMapping("/api/pos/{storeId}/notifications")
class PosNotificationController(
    private val sseNotificationService: SseNotificationService
) {
    // 1. 티켓 발급
    @GetMapping("/ticket")
    fun getTicket(@AuthenticationPrincipal user: User): ResponseEntity<Map<String, String>> {

        val ticket = sseNotificationService.createTicket(storeId)
        return ResponseEntity.ok(mapOf("ticket" to ticket))
    }

    // 2. 구독
    @GetMapping("/subscribe")
    fun subscribe(
        @RequestParam ticket: String,
        @RequestHeader(value = "Last-Event-ID", required = false) lastEventId: String?
    ): SseEmitter {
        return sseNotificationService.subscribe(ticket, lastEventId)
    }
}