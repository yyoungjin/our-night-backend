package com.ournight.api_server.api.host.controller.kitchen
import com.ournight.api_server.domain.order.service.OrderCommandService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/kitchen/order-items")
class KitchenOrderController(
    private val orderCommandService: OrderCommandService,
) {
    // 1. 조리 시작
    // 주문서에서 [조리 시작] 버튼 클릭
    @PatchMapping("/{itemId}/start")
    fun startCooking(@PathVariable itemId: UUID): ResponseEntity<Void> {
        orderCommandService.startCookingItem(itemId)
        return ResponseEntity.ok().build()
    }

    // 2. 조리 완료
    // 음식이 완성되어 [조리 완료] 버튼 클릭 -> 홀 스태프 서빙 목록으로 이동
    @PatchMapping("/{itemId}/complete")
    fun completeCooking(@PathVariable itemId: UUID): ResponseEntity<Void> {
        orderCommandService.completeCookingItem(itemId)
        return ResponseEntity.ok().build()
    }
}