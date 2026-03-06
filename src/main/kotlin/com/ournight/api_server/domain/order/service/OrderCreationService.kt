package com.ournight.api_server.domain.order.service

import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.CartItem
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.model.OutOfStockException
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.model.StoreTableStatus
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class OrderCreationService(
    private val orderRepository: OrderRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeMenuRepository: StoreMenuRepository,
    private val storeRepository: StoreRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    fun createOrderFromCart(
        tableId: UUID,
        userId: UUID,
        commitId: UUID,
        items: List<CartItem>,
        cartVersion: Int
    ): UUID {
        val menuIds = items.map { it.menuId }
        val storeId = storeTableRepository.findById(tableId)
            .orElseThrow { IllegalStateException("Table not found") }
            .store.id!!

        // stock/판매 가능 검증
        val unavailableMenuIds = storeMenuRepository.findUnavailableMenuIds(storeId, menuIds)
        if (unavailableMenuIds.isNotEmpty()) throw OutOfStockException(unavailableMenuIds)

        val storeRef = storeRepository.getReferenceById(storeId)
        val tableRef = storeTableRepository.getReferenceById(tableId)

        val menus = storeMenuRepository.findAllByIds(menuIds)
        val menuMap = menus.associateBy { it.id }

        if (tableRef.status != StoreTableStatus.OCCUPIED) tableRef.occupy()

        tableRef.currentSessionSeq += 1
        val seq = tableRef.currentSessionSeq

        val order = Order(
            store = storeRef,
            storeTable = tableRef,
            userId = userId,
            commitId = commitId,
            cartVersion = cartVersion,
            status = OrderStatus.PENDING_PAYMENT,
            tableOrderSequence = seq
        )

        items.forEach { cartItem ->
            val menu = menuMap[cartItem.menuId]
                ?: throw IllegalStateException("Menu not found: ${cartItem.menuId}")

            val orderItem = OrderItem(
                order = order,
                menu = menu,
                quantity = cartItem.qty,
                price = menu.salePrice,
                name = menu.name,
                status = OrderItemStatus.WAITING
            )
            order.addOrderItem(orderItem)
        }

        val savedOrder = orderRepository.save(order)

        eventPublisher.publishEvent(
            PaymentVerificationNeededEvent(
                storeId = savedOrder.store.id!!,
                orderId = savedOrder.id!!,
                tableNumber = savedOrder.storeTable.tableNumber.toString(),
                totalAmount = savedOrder.totalAmount
            )
        )

        return savedOrder.id!!
    }
}