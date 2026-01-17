package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.OrderRequest
import com.ournight.api_server.api.customer.dto.OrderResponse
import com.ournight.api_server.domain.order.service.OrderCommandService
import com.ournight.api_server.domain.order.service.OrderQueryService
import com.ournight.api_server.domain.user.model.User
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/customer/orders")
class CustomerOrderController(
    private val orderCommandService: OrderCommandService,
    private val orderQueryService: OrderQueryService
) {

    @PostMapping
    fun createOrder(
        @AuthenticationPrincipal user: User,
        @RequestBody @Valid request: OrderRequest
    ): ResponseEntity<OrderResponse> {

        val orderId = orderCommandService.createOrderFromCart(
            userId = user.id!!,
            tableId = request.tableId,
            storeId = request.storeId
        )

        val response = orderQueryService.getOrderDetails(orderId)
        return ResponseEntity.ok(response)
    }

    // 입금 완료 ("입금했어요" 버튼)
    @PostMapping("/{orderId}/payment-verification")
    fun notifyPaymentComplete(
        @AuthenticationPrincipal user: User,
        @PathVariable orderId: UUID
    ): ResponseEntity<Void> {
        orderCommandService.notifyPaymentComplete(orderId, user.id!!)
        return ResponseEntity.ok().build()
    }

    // 내 주문 내역 조회
    @GetMapping("/{orderId}")
    fun getOrderDetails(
        @AuthenticationPrincipal user: User,
        @PathVariable orderId: UUID
    ): ResponseEntity<OrderResponse> {
        val response = orderQueryService.getOrderDetails(orderId)
        return ResponseEntity.ok(response)
    }

}