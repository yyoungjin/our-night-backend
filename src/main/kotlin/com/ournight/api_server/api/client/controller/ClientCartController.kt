package com.ournight.api_server.api.client.controller

import com.ournight.api_server.api.client.dto.AddCartItemRequest
import com.ournight.api_server.api.client.dto.CartDto
import com.ournight.api_server.api.client.dto.CartItemDto
import com.ournight.api_server.api.client.dto.UpdateCartItemRequest
import com.ournight.api_server.domain.order.repository.CartRepository
import com.ournight.api_server.domain.order.service.CartService
import com.ournight.api_server.domain.user.model.User
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import kotlin.collections.emptyList

@RestController
@RequestMapping("/api/client/carts")
class ClientCartController(
    private val cartService: CartService,
    private val cartRepository: CartRepository
) {

    @GetMapping("/{tableId}")
    fun getCart(@PathVariable tableId: UUID): ResponseEntity<CartDto> {
        val cartDto = cartService.getCart(tableId)
        return ResponseEntity.ok(cartDto)
    }

    @PostMapping("/items")
    fun addItem(
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @AuthenticationPrincipal user: User,
        @RequestBody @Valid request: AddCartItemRequest
    ): ResponseEntity<Void> {
        cartService.addItemToCart(
            tableId = request.tableId,
            menuId = request.menuId,
            quantity = request.quantity,
            userId = user.id!!,
            idempotencyKey
        )
        return ResponseEntity.ok().build()
    }

    @PatchMapping("/items")
    fun updateItemQuantity(
        @RequestBody @Valid request: UpdateCartItemRequest
    ): ResponseEntity<Void> {
        cartService.updateItemQuantity(
            tableId = request.tableId,
            menuId = request.menuId,
            quantity = request.quantity
        )
        return ResponseEntity.ok().build()
    }

    @DeleteMapping("/{tableId}/items/{menuId}")
    fun removeItem(
        @PathVariable tableId: UUID,
        @PathVariable menuId: UUID
    ): ResponseEntity<Void> {
        cartService.removeItemFromCart(tableId, menuId)
        return ResponseEntity.ok().build()
    }

    @DeleteMapping("/{tableId}")
    fun clearCart(
        @PathVariable tableId: UUID
    ): ResponseEntity<Void> {
        cartService.clearCart(tableId)
        return ResponseEntity.ok().build()
    }
}