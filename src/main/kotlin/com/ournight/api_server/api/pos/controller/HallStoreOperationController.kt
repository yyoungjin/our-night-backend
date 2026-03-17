package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.host.dto.StoreMenuCategoryResponse
import com.ournight.api_server.api.host.dto.StoreMenuResponse
import com.ournight.api_server.api.pos.dto.OrderRoundResponse
import com.ournight.api_server.api.pos.dto.StoreMenuCategoryResult
import com.ournight.api_server.api.pos.dto.StoreMenuResult
import com.ournight.api_server.domain.order.service.OrderService
import com.ournight.api_server.domain.store.application.StoreMenuService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall")
class HallStoreOperationController(
    private val storeMenuService: StoreMenuService,
    private val orderService: OrderService,
) {

    @GetMapping("/categories")
    fun listCategories(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<StoreMenuCategoryResult>> {
        return ResponseEntity.ok(storeMenuService.listCategoriesForPos(storeId))
    }

    @GetMapping("/categories/{categoryId}/menus")
    fun getMenusByCategory(
        @PathVariable storeId: UUID,
        @PathVariable categoryId: UUID
    ): ResponseEntity<List<StoreMenuResult>> {
        return ResponseEntity.ok(
            storeMenuService.getMenusByCategoryId(storeId, categoryId)
        )
    }

    // 참고: 현재 세션의 주문만 표시
    @GetMapping("/tables/{tableId}/active-order-rounds")
    fun getActiveOrderRounds(
        @PathVariable storeId: UUID,
        @PathVariable tableId: UUID
    ): ResponseEntity<List<OrderRoundResponse>> {
        val rounds = orderService.findRoundsByTable(storeId, tableId)
        return ResponseEntity.ok(rounds)
    }
}