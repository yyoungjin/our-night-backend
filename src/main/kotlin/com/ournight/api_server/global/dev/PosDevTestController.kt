package com.ournight.api_server.global.dev

import com.ournight.api_server.domain.notification.event.HallOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemIncreasedEvent
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/dev/test")
class PosDevTestController(
    private val orderItemRepository: OrderItemRepository,
    private val applicationEventPublisher: ApplicationEventPublisher,
) {

    @PostMapping("/items/{orderItemId}/adjust")
    @Transactional
    fun adjustItem(
        @PathVariable orderItemId: UUID,
        @RequestParam type: String,
        @RequestParam storeId: UUID
    ) {
        val item = orderItemRepository.findById(orderItemId)
            .orElseThrow { IllegalArgumentException("Item not found: $orderItemId") }

        val order = item.order
        val tableNumber = order.session.table.tableNumber // Int 타입

        when (type.uppercase()) {
            "INCREASE" -> {
                applicationEventPublisher.publishEvent(
                    HallOrderItemIncreasedEvent(
                        storeId = storeId,
                        orderId = order.id!!,
                        orderItemId = item.id!!,
                        tableNumber = tableNumber,
                        menuName = item.name,
                        increasedQty = 1,
                        currentQty = item.quantity + 1,
                        eventStatus = "UPDATED"
                    )
                )
            }
            "DECREASE" -> {
                applicationEventPublisher.publishEvent(
                    HallOrderItemDecreasedEvent(
                        storeId = storeId,
                        orderId = order.id!!,
                        orderItemId = item.id!!,
                        orderItemChangeId = UUID.randomUUID(),
                        tableNumber = tableNumber,
                        menuName = item.name,
                        decreasedQty = 1,
                        currentQty = item.quantity - 1,
                        eventStatus = "UPDATED"
                    )
                )
            }
            "CANCEL" -> {
                applicationEventPublisher.publishEvent(
                    HallOrderItemCanceledEvent(
                        storeId = storeId,
                        orderId = order.id!!,
                        orderItemId = item.id!!,
                        orderItemChangeId = UUID.randomUUID(),
                        tableNumber = tableNumber,
                        menuName = item.name,
                        previousStatus = item.status.name,
                        eventStatus = "SUPERSEDED"
                    )
                )
            }
        }
    }
}