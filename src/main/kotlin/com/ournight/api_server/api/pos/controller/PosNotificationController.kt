package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.domain.notification.service.SseNotificationService
import com.ournight.api_server.domain.store.application.StoreService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/notifications")
class PosNotificationController(
    private val storeService: StoreService,
    private val sseNotificationService: SseNotificationService
) {
    // 1. 티켓 발급
    @GetMapping("/ticket")
    fun getTicket(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
    ): ResponseEntity<Map<String, String>> {

        storeService.assertHost(storeId, user.id!!)
        val ticket = sseNotificationService.createTicket(storeId)
        return ResponseEntity.ok(mapOf("ticket" to ticket))
    }

    // 2. 구독
    @GetMapping("/subscribe/{role}", produces = ["text/event-stream"])
    fun subscribe(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable role: String,
        @RequestParam ticket: String,
        @RequestHeader(value = "Last-Event-ID", required = false) lastEventId: String?
    ): SseEmitter {
        storeService.assertHost(storeId, user.id!!)
        return sseNotificationService.subscribe(ticket, role, lastEventId)
    }
}