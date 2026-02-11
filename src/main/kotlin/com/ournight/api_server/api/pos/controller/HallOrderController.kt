package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.pos.dto.HallPaymentResponse
import com.ournight.api_server.api.pos.dto.HallServingResponse
import com.ournight.api_server.api.pos.dto.OrderItemCancelRequest
import com.ournight.api_server.api.pos.dto.OrderItemQtyDeltaRequest
import com.ournight.api_server.domain.order.service.OrderService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall/orders/{orderId}")
class HallOrderController(
    private val orderService: OrderService
) {
    // 1. 입금 확인 및 주문 확정
    @PostMapping("/confirm")
    fun confirmOrder(
        @PathVariable orderId: UUID,
        @PathVariable storeId: UUID,
    ): ResponseEntity<Void> {
        orderService.confirmOrder(orderId)
        return ResponseEntity.ok().build()
    }

    // 2. 서빙 완료 처리
    @PatchMapping("/items/{itemId}/serve")
    fun completeServingItem(
        @PathVariable itemId: UUID
    ): ResponseEntity<Void> {
        orderService.completeServingItem(itemId)
        return ResponseEntity.ok().build()
    }

    // 3. 주문 취소
    @PostMapping("/cancel")
    fun cancelOrder(
        @PathVariable storeId: UUID,
        @PathVariable orderId: UUID
    ): ResponseEntity<Void> {
        orderService.cancelOrder(orderId)
        return ResponseEntity.ok().build()
    }

    // 4. 일부 아이템 취소
    @PostMapping("/order-items/{orderItemId}/cancel")
    fun cancelOrderItem(
        @PathVariable orderItemId: UUID,
        @RequestBody request: OrderItemCancelRequest
    ): ResponseEntity<Void> {
        orderService.cancelOrderItem(orderItemId, request)
        return ResponseEntity.noContent().build()
    }

    // 일부 아이템 수량 변경 (델타 반영 방식)
    @PatchMapping("/order-items/{orderItemId}/delta")
    fun changeQtyByDelta(
        @PathVariable orderItemId: UUID,
        @RequestBody request: OrderItemQtyDeltaRequest
    ): ResponseEntity<Void> {
        orderService.changeOrderItemQtyByDelta(orderItemId, request)
        return ResponseEntity.noContent().build()
    }


    @GetMapping("/pending-payments")
    fun getPendingPayments(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<HallPaymentResponse>> {
        val orders = orderService.getPendingPaymentOrders(storeId)
        return ResponseEntity.ok(orders)
    }

    @GetMapping("/pending-servings")
    fun getPendingServings(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<HallServingResponse>> {
        val items = orderService.getServingPendingItems(storeId)
        return ResponseEntity.ok(items)
    }
}