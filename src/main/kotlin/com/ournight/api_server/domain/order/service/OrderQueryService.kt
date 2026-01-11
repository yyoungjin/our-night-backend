package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.customer.dto.OrderItemResponse
import com.ournight.api_server.api.customer.dto.OrderResponse
import com.ournight.api_server.domain.order.repository.OrderRepository
import org.springframework.transaction.annotation.Transactional
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@Transactional(readOnly = true)
class OrderQueryService(
    private val orderRepository: OrderRepository
) {
    fun getOrderDetails(orderId: UUID): OrderResponse {
        val order = orderRepository.findOrderWithDetails(orderId)
            ?: throw IllegalArgumentException("Order not found with id: $orderId")

        return OrderResponse(
            orderId = order.id!!,
            storeName = order.store.name,
            tableNumber = order.storeTable.tableNumber,
            totalAmount = order.totalAmount,
            status = order.status,
            bankName = order.store.bankName,
            accountNumber = order.store.accountNumber,
            items = order.orderItems.map { item ->
                OrderItemResponse(
                    menuName = item.name,
                    quantity = item.quantity,
                    price = item.price
                )
            }
        )
    }
}