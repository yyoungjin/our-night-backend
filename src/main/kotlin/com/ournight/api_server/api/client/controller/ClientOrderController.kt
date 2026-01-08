package com.ournight.api_server.api.client.controller

import com.ournight.api_server.api.client.dto.OrderRequest
import com.ournight.api_server.api.client.dto.OrderResponse
import com.ournight.api_server.domain.order.service.OrderCommandService
import com.ournight.api_server.domain.order.service.OrderQueryService
import com.ournight.api_server.domain.user.model.User
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("api/client/orders")
class ClientOrderController(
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
            tableId = request.tableId
        )

        val response = orderQueryService.getOrderDetails(orderId)
        return ResponseEntity.ok(response)
    }
}