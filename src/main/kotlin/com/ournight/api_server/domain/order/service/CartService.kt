package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.client.dto.CartDto
import com.ournight.api_server.api.client.dto.CartItemDto
import com.ournight.api_server.domain.order.event.CartClearedEvent
import com.ournight.api_server.domain.order.event.CartItemRemovedEvent
import com.ournight.api_server.domain.order.event.CartItemUpdatedEvent
import com.ournight.api_server.domain.order.repository.CartItemRepository
import com.ournight.api_server.domain.order.repository.CartRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.global.annotation.Idempotent
import java.math.BigDecimal
import java.util.UUID

@Service
class CartService(
    private val cartRepository: CartRepository,
    private val cartItemRepository: CartItemRepository,
    private val cartCreationService: CartCreationService,
    private val storeMenuRepository: StoreMenuRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {
    @Transactional
    @Idempotent(key = "#requestId", ttlSeconds = 5)
    fun addItemToCart(tableId: UUID, menuId: UUID, quantity: Int, userId: UUID, requestId: String) {
        // 0. [Pass 검증] TODO: 이 유저가 유효한 입장권을 가지고 있는가?

        // 1. [Fetch Join] 메뉴와 가게 정보를 한 번에 조회하여 상태 검증
        val menu = storeMenuRepository.findByIdWithStore(menuId)
            ?: throw IllegalArgumentException("존재하지 않는 메뉴입니다.")

        // 2. [Business Logic] 판매 가능 여부 체크
        if (menu.status == MenuStatus.SOLD_OUT) {
            throw IllegalStateException("품절된 메뉴입니다.")
        }
        if (!menu.store.isActive) {
            throw IllegalStateException("현재 주문이 불가능한 가게입니다.")
        }

        // 3. 장바구니 조회 (없으면 생성)
        val cart = cartCreationService.getOrCreateCart(tableId)

        // 4. Native Upsert 실행
        val updatedQuantity = cartItemRepository.upsertItem(
            id = UUID.randomUUID(),
            cartId = cart.id!!,
            menuId = menuId,
            quantity = quantity,
            userId = userId
        )

        // 4. 이벤트 발행
        eventPublisher.publishEvent(
            CartItemUpdatedEvent(
                tableId = tableId,
                cartId = cart.id!!,
                menuId = menuId,
                quantity = updatedQuantity
            )
        )
    }


    @Transactional
    fun updateItemQuantity(tableId: UUID, menuId: UUID, quantity: Int) {
        // 수량이 0 이하면 삭제 로직으로 위임
        if (quantity <= 0) {
            removeItemFromCart(tableId, menuId)
            return
        }

        val cart = cartRepository.findByTableId(tableId)
            ?: throw IllegalArgumentException("장바구니가 존재하지 않습니다.")

        val updatedQuantity = cartItemRepository.updateQuantity(cart.id!!, menuId, quantity)
            ?: throw IllegalArgumentException("해당 메뉴가 장바구니에 없습니다.")

        eventPublisher.publishEvent(
            CartItemUpdatedEvent(
                tableId = tableId,
                cartId = cart.id!!,
                menuId = menuId,
                quantity = updatedQuantity
            )
        )
    }

    @Transactional
    fun removeItemFromCart(tableId: UUID, menuId: UUID) {
        val cart = cartRepository.findByTableId(tableId) ?: return

        cartItemRepository.deleteItem(cart.id!!, menuId)

        eventPublisher.publishEvent(
            CartItemRemovedEvent(
                tableId = tableId,
                cartId = cart.id!!,
                menuId = menuId
            )
        )
    }

    @Transactional
    fun clearCart(tableId: UUID) {
        val cart = cartRepository.findByTableId(tableId) ?: return

        cartItemRepository.clearCart(cart.id!!)

        eventPublisher.publishEvent(CartClearedEvent(tableId, cart.id!!))
    }

    @Transactional(readOnly = true)
    fun getCart(tableId: UUID): CartDto {
        // 1. 장바구니 조회
        val cart = cartRepository.findByTableIdWithItems(tableId) ?: return CartDto.empty(tableId)

        if (cart.items.isEmpty()) {
            return CartDto.empty(tableId)
        }

        // 2. 메뉴 정보 일괄 조회
        val menuIds = cart.items.map { it.menuId }
        val menus = storeMenuRepository.findAllById(menuIds)
            .associateBy { it.id }

        // 3. DTO 변환 및 데이터 조합
        var totalPrice = BigDecimal.ZERO
        val itemDtos = cart.items.mapNotNull { item ->
            val menu = menus[item.menuId]
            if (menu == null) return@mapNotNull null // 메뉴가 삭제된 경우 제외

            val subTotal = menu.salePrice.multiply(BigDecimal(item.quantity))
            totalPrice = totalPrice.add(subTotal)

            CartItemDto(
                menuId = item.menuId,
                menuName = menu.name,
                price = menu.salePrice,
                quantity = item.quantity,
                subTotal = subTotal,
                addedByUserId = item.addedByUserId
            )
        }

        return CartDto(
            tableId = cart.tableId,
            items = itemDtos,
            totalPrice = totalPrice
        )
    }
}