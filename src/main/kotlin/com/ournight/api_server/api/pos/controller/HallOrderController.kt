package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.domain.order.service.OrderCommandService
import com.ournight.api_server.domain.user.model.User
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.security.Principal
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall/orders")
class HallOrderController(
    private val orderCommandService: OrderCommandService
) {
    // 1. 입금 확인 및 주문 확정
    @PostMapping("/{orderId}/confirm")
    fun confirmOrder(
        @PathVariable orderId: UUID,
        @PathVariable storeId: UUID,
        @AuthenticationPrincipal user: User
    ): ResponseEntity<Void> {
        orderCommandService.confirmOrder(orderId)
        return ResponseEntity.ok().build()
    }

    // 2. 서빙 완료 처리
    @PatchMapping("/{orderId}/items/{itemId}/serve")
    fun completeServingItem(@PathVariable itemId: UUID): ResponseEntity<Void> {
        orderCommandService.completeServingItem(itemId)
        return ResponseEntity.ok().build()
    }
}