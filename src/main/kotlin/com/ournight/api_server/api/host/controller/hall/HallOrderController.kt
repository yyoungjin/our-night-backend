package com.ournight.api_server.api.host.controller.hall
import com.ournight.api_server.domain.order.service.OrderCommandService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall")
class HallOrderController(
    private val orderCommandService: OrderCommandService
) {
    // 1. 입금 확인 및 주문 확정
    @PostMapping("/orders/{orderId}/confirm")
    fun confirmOrder(@PathVariable orderId: UUID): ResponseEntity<Void> {
        orderCommandService.confirmOrder(orderId)
        return ResponseEntity.ok().build()
    }

    // 2. 서빙 완료 처리
    @PatchMapping("/order-items/{itemId}/serve")
    fun completeServingItem(@PathVariable itemId: UUID): ResponseEntity<Void> {
        orderCommandService.completeServingItem(itemId)
        return ResponseEntity.ok().build()
    }
}