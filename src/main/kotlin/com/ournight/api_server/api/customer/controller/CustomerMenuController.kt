package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.CustomerMenuDetailResponse
import com.ournight.api_server.domain.store.application.StoreMenuService
import com.ournight.api_server.domain.store.domain.MenuStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/client/menus")
class CustomerMenuController(
    private val storeMenuService: StoreMenuService
) {
    @GetMapping("/{menuId}")
    fun getMenuDetail(@PathVariable menuId: UUID): ResponseEntity<CustomerMenuDetailResponse> {
        val menu = storeMenuService.getMenuById(menuId)
            ?: return ResponseEntity.notFound().build()

        val response = CustomerMenuDetailResponse(
            id = menu.id!!,
            name = menu.name,
            price = menu.salePrice,
            description = menu.description,
            imageUrl = menu.imageUrl,
            isSoldOut = (menu.status == MenuStatus.SOLD_OUT),
            isRecommended = menu.isRecommended
        )

        return ResponseEntity.ok(response)
    }
}