package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.OrderResponse
import com.ournight.api_server.domain.order.service.OrderService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/customer/orders")
class CustomerOrderController(
    private val orderService: OrderService,
) {


    // 입금 완료 ("입금했어요" 버튼)
    @PostMapping("/{orderId}/payment-verification")
    fun notifyPaymentComplete(
        @LoginUser user: User,
        @PathVariable orderId: UUID
    ): ResponseEntity<Void> {
        orderService.notifyPaymentComplete(orderId, user.id!!)
        return ResponseEntity.ok().build()
    }

    // 내 주문 내역 조회  TODO: table 세션 논리 완성 후 다시
//    @GetMapping()
//    fun getOrders(
//        @AuthenticationPrincipal user: User,
//    ): ResponseEntity<OrderResponse> {
//        val response = orderService.getOrders()
//        return ResponseEntity.ok(response)
//    }

}