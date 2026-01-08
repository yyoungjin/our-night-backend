package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.client.dto.OrderItemDto
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.MenuStatus
import org.springframework.transaction.annotation.Transactional
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
@Transactional
class OrderCommandService(
    private val cartService: CartService,
    private val orderRepository: OrderRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeMenuRepository: StoreMenuRepository
    //private val passRepository: PassRepository
) {

    fun createOrderFromCart(userId: UUID, tableId: UUID): UUID {
        // 0. [Pass 검증] TODO: 이 유저가 유효한 입장권을 가지고 있는가?

        // 1. [Cart 조회] 현재 테이블의 장바구니 내역 조회

        val cartDto = cartService.getCart(tableId)

        if (cartDto.items.isEmpty()) {
            throw IllegalArgumentException("장바구니가 비어있어 주문할 수 없습니다.")
        }

        // 2. [Store & Table 검증]
        val storeTable = storeTableRepository.findById(tableId)
            .orElseThrow { IllegalStateException("Table $tableId not found") }
        val store = storeTable.store

        if (!store.isActive) {
            throw IllegalArgumentException("현재 영업 중인 매장이 아닙니다.")
        }

        // 3. [Order 객체 생성] 초기 상태
        val order = Order(
            userId = userId,
            store = store,
            storeTable = storeTable,
            status = OrderStatus.PENDING_PAYMENT
        )

        // 4. [CartItem -> OrderItem 변환] 및 재고/가격 검증
        val menuIds = cartDto.items.map { it.menuId }.distinct()
        val menus = storeMenuRepository.findAllById(menuIds).associateBy { it.id }

        var calculatedTotalAmount = BigDecimal.ZERO

        cartDto.items.forEach { cartItem ->
            val menu = menus[cartItem.menuId]
                ?: throw IllegalArgumentException("메뉴 정보가 변경되었습니다. 다시 담아주세요.")

            // 품절 체크
            if (menu.status != MenuStatus.ON_SALE) {
                throw IllegalStateException("메뉴 '${menu.name}'은(는) 품절되어 주문할 수 없습니다.")
            }

            val currentPrice = BigDecimal.valueOf(menu.salePrice.toLong())

            // 주문 총액 계산
            calculatedTotalAmount = calculatedTotalAmount.add(
                currentPrice.multiply(BigDecimal(cartItem.quantity))
            )

            // OrderItem 생성
            val orderItem = OrderItem(
                order = order,
                menu = menu,
                quantity = cartItem.quantity,
                name = menu.name,
                price = currentPrice
            )
            order.addOrderItem(orderItem)
        }

        // 5. [주문 저장]
        order.totalAmount = calculatedTotalAmount
        val savedOrder = orderRepository.save(order)

        // 6. [장바구니 비우기 (중요)]
        cartService.clearCart(tableId)

        return savedOrder.id!!
    }

    fun confirmOrderPayment(orderId: UUID) {
        val order = orderRepository.findById(orderId)
            .orElseThrow { IllegalArgumentException("Order not found: $orderId") }

        order.approvePayment() // 상태 변경: PENDING -> COOKING
        // TODO:
    }
}