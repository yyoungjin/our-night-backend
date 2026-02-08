package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.pos.dto.KitchenOrderGroupResponse
import com.ournight.api_server.domain.order.service.OrderService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/kitchen")
class KitchenOrderController(
    private val orderService: OrderService,
) {
    // 1. 조리 시작
    // 주문서에서 [조리 시작] 버튼 클릭
    @PatchMapping("/order-items/{itemId}/start")
    fun startCooking(@PathVariable itemId: UUID): ResponseEntity<Void> {
        orderService.startCookingItem(itemId)
        return ResponseEntity.ok().build()
    }

    // 2. 조리 완료
    // 음식이 완성되어 [조리 완료] 버튼 클릭 -> 홀 스태프 서빙 목록으로 이동
    @PatchMapping("/order-items/{itemId}/complete")
    fun completeCooking(@PathVariable itemId: UUID): ResponseEntity<Void> {
        orderService.completeCookingItem(itemId)
        return ResponseEntity.ok().build()
    }

    @GetMapping("/active-items")
    fun getActiveKitchenItems(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<KitchenOrderGroupResponse>> {
        val items = orderService.getKitchenPendingItems(storeId)
        return ResponseEntity.ok(items)
    }
}