package com.ournight.api_server.api.host.controller

import com.ournight.api_server.domain.store.application.StoreMenuService
import com.ournight.api_server.api.host.dto.StoreMenuCreateRequest
import com.ournight.api_server.api.host.dto.StoreMenuResponse
import com.ournight.api_server.api.host.dto.StoreMenuUpdateRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/host/stores/{storeId}")
class HostMenuController(
    private val storeMenuService: StoreMenuService
) {
    @PostMapping("/menus")
    fun createMenu(
        @PathVariable storeId: UUID,
        @RequestBody request: StoreMenuCreateRequest
    ): ResponseEntity<StoreMenuResponse> {
        val menu = storeMenuService.createMenu(storeId, request)

        return ResponseEntity.status(HttpStatus.CREATED).body(
            StoreMenuResponse(
                id = menu.id!!,
                categoryId = menu.category.id,
                name = menu.name,
                salePrice = menu.salePrice,
                imageUrl = menu.imageUrl,
                status = menu.status
            )
        )
    }

    @PutMapping("/menus/{menuId}")
    fun updateMenu(
        @PathVariable storeId: UUID,
        @PathVariable menuId: UUID,
        @RequestBody request: StoreMenuUpdateRequest
    ): ResponseEntity<StoreMenuResponse> {
        val menu = storeMenuService.updateMenu(menuId, request)

        return ResponseEntity.ok(
            StoreMenuResponse(
                id = menu.id!!,
                categoryId = menu.category.id,
                name = menu.name,
                salePrice = menu.salePrice,
                imageUrl = menu.imageUrl,
                status = menu.status
            )
        )
    }

    @DeleteMapping("/menus/{menuId}")
    fun deleteMenu(
        @PathVariable storeId: UUID,
        @PathVariable menuId: UUID
    ): ResponseEntity<Void> {
        return if (storeMenuService.deleteMenu(menuId)) {
            ResponseEntity.noContent().build()
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping("/menus")
    fun getMenusByStoreId(@PathVariable storeId: UUID): ResponseEntity<List<StoreMenuResponse>> {
        val menus = storeMenuService.getMenusByStoreId(storeId)
        val response = menus.map { menu ->
            StoreMenuResponse(
                id = menu.id!!,
                categoryId = menu.category.id,
                name = menu.name,
                salePrice = menu.salePrice,
                imageUrl = menu.imageUrl,
                status = menu.status
            )
        }
        return ResponseEntity.ok(response)
    }

    @GetMapping("/menus/{menuId}")
    fun getMenuById(
        @PathVariable storeId: UUID,
        @PathVariable menuId: UUID
    ): ResponseEntity<StoreMenuResponse> {
        val menu = storeMenuService.getMenuById(menuId)
            ?: return ResponseEntity.notFound().build()

        return ResponseEntity.ok(
            StoreMenuResponse(
                id = menu.id!!,
                categoryId = menu.category.id,
                name = menu.name,
                salePrice = menu.salePrice,
                imageUrl = menu.imageUrl,
                status = menu.status
            )
        )
    }
}