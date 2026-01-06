package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.client.dto.OrderItemDto
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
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
    private val orderRepository: OrderRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeMenuRepository: StoreMenuRepository
    //private val passRepository: PassRepository
) {
    fun createOrder(userId: UUID, tableId: UUID, items: List<OrderItemDto>): UUID {
        // 1. TODO: [pre condition] 유효한 Pass 소지 확인
        // passRepository.validatePass(userId)

        // 2. store 검증
        val storeTable = storeTableRepository.findById(tableId)
            .orElseThrow { IllegalStateException("Table $tableId not found") }
        val store = storeTable.store

        if (!store.isActive) {
            throw IllegalArgumentException("현재 영업 중인 매장이 아닙니다.")
        }

        // 3. Order 객체 생성 (아직 Item 없음, 금액 0)
        val order = Order(
            userId = userId,
            store = store,
            storeTable = storeTable
        )

        // 4. Items 순회 및 OrderItem 생성
        val menuIds = items.map { it.menuId }.distinct()
        val menus = storeMenuRepository.findAllById(menuIds)
        if (menus.size != menuIds.size) {
            throw IllegalArgumentException("요청한 메뉴 중 존재하지 않는 메뉴가 포함되어 있습니다.")
        }
        val menuMap = menus.associateBy { it.id }

        var calculatedTotalAmount = BigDecimal.ZERO

        items.forEach { itemDto ->
            // DB 조회가 아닌 Map 조회 (쿼리 발생 X)
            val menu = menuMap[itemDto.menuId]
                ?: throw IllegalArgumentException("Menu not found map: ${itemDto.menuId}")

            // 품절/상태 체크
            if (menu.isSoldOut || menu.status != MenuStatus.ON_SALE) {
                throw IllegalStateException("메뉴 '${menu.name}'은(는) 현재 주문할 수 없습니다.")
            }

            val currentPrice = BigDecimal.valueOf(menu.salePrice.toLong())

            calculatedTotalAmount = calculatedTotalAmount.add(
                currentPrice.multiply(BigDecimal(itemDto.quantity))
            )

            // OrderItem 생성
            val orderItem = OrderItem(
                order = order,
                menu = menu,
                quantity = itemDto.quantity,
                name = menu.name,
                price = currentPrice
            )
            order.addOrderItem(orderItem)
        }

        // 5. 총 금액 설정
        order.totalAmount = calculatedTotalAmount
        // 6. 저장
        val savedOrder = orderRepository.save(order)

        return savedOrder.id!!
    }

    fun confirmOrderPayment(orderId: UUID) {
        val order = orderRepository.findById(orderId)
            .orElseThrow { IllegalArgumentException("Order not found: $orderId") }

        order.approvePayment() // 상태 변경: PENDING -> COOKING
        // TODO: FCM 알림 발송 로직 (User에게)
    }
}