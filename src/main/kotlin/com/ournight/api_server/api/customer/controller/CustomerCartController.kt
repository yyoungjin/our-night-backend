package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.AddCartItemRequest
import com.ournight.api_server.api.customer.dto.CartDto
import com.ournight.api_server.api.customer.dto.UpdateCartItemRequest
import com.ournight.api_server.domain.order.service.CartService
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.user.model.User
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/customer/tables/{tableId}/cart")
class CustomerCartController(
    private val cartService: CartService,
    private val storeTableService: StoreTableService
) {

    @GetMapping
    fun getCart(
        @PathVariable tableId: UUID,
        @AuthenticationPrincipal user: User
    ): ResponseEntity<CartDto> {
        storeTableService.validateOrOccupy(tableId, user.id!!)
        val cartDto = cartService.getCart(tableId)
        return ResponseEntity.ok(cartDto)
    }

    @PostMapping("/items")
    fun addItem(
        @PathVariable tableId: UUID,
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @RequestHeader("X-Timestamp") clientTimestamp: Long,
        @AuthenticationPrincipal user: User,
        @RequestBody @Valid request: AddCartItemRequest
    ): ResponseEntity<Void> {
        storeTableService.validateOrOccupy(tableId, user.id!!)

        cartService.addItemToCart(
            tableId = tableId,
            storeId = request.storeId,
            menuId = request.menuId,
            quantity = request.quantity,
            requestId = idempotencyKey,
            clientTimestamp = clientTimestamp
        )
        return ResponseEntity.ok().build()
    }


    @PatchMapping("/items/{menuId}")
    fun updateItemQuantity(
        @PathVariable tableId: UUID,
        @PathVariable menuId: UUID,
        @RequestHeader("X-Timestamp") clientTimestamp: Long,
        @AuthenticationPrincipal user: User,
        @RequestBody @Valid request: UpdateCartItemRequest
    ): ResponseEntity<Void> {
        storeTableService.validateOrOccupy(tableId, user.id!!)

        cartService.updateItemQuantity(
            tableId = tableId,
            menuId = menuId,
            delta = request.quantity,
            clientTimestamp = clientTimestamp,
            storeId = request.storeId
        )
        return ResponseEntity.ok().build()
    }

    @DeleteMapping("/items/{menuId}")
    fun removeItem(
        @PathVariable tableId: UUID,
        @PathVariable menuId: UUID,
        @RequestParam storeId: UUID,
        @RequestHeader("X-Timestamp") clientTimestamp: Long,
        @AuthenticationPrincipal user: User
    ): ResponseEntity<Void> {
        storeTableService.validateOrOccupy(tableId, user.id!!)

        cartService.removeItemFromCart(
            tableId = tableId,
            storeId = storeId,
            menuId = menuId,
            clientTimestamp = clientTimestamp
        )
        return ResponseEntity.ok().build()
    }

    @DeleteMapping
    fun clearCart(
        @PathVariable tableId: UUID,
        @RequestParam storeId: UUID,
        @RequestHeader("X-Timestamp") clientTimestamp: Long,
        @AuthenticationPrincipal user: User
    ): ResponseEntity<Void> {
        storeTableService.validateOrOccupy(tableId, user.id!!)

        cartService.clearCart(
            tableId = tableId,
            storeId = storeId,
            clientTimestamp = clientTimestamp
        )
        return ResponseEntity.ok().build()
    }
}