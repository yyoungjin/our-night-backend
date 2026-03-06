package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.pos.dto.OrderItemCancelRequest
import com.ournight.api_server.api.pos.dto.OrderItemQtyDeltaRequest
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemIncreasedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemIncreasedEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import com.ournight.api_server.domain.order.domain.OrderItemChange
import com.ournight.api_server.domain.order.domain.OrderItemChangeType
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.OrderItemChangeRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import kotlin.math.abs

@Service
@Transactional
class OrderCommandService(
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val orderItemChangeRepository: OrderItemChangeRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    fun notifyPaymentComplete(orderId: UUID, userId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        if (order.status != OrderStatus.PENDING_PAYMENT) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "입금 확인 요청을 할 수 없는 상태입니다.")
        }

        // todo: 이 주문 테이블에 해당 user 접근 권한 체크
        order.markPaymentVerifying()

        eventPublisher.publishEvent(
            PaymentVerificationNeededEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                tableNumber = order.storeTable.tableNumber.toString(),
                totalAmount = order.totalAmount
            )
        )
    }

    fun confirmOrder(orderId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val items = orderItemRepository.findAllByOrderIdForUpdate(orderId)

        if (order.status == OrderStatus.CONFIRMED) return

        order.confirm()

        eventPublisher.publishEvent(
            HallPaymentResolvedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                tableNumber = order.storeTable.tableNumber.toString()
            )
        )

        items.forEach { orderItem ->
            if (orderItem.menu.requiresCooking) {
                orderItem.status = OrderItemStatus.COOKING
                eventPublisher.publishEvent(
                    CookingRequestedEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = orderItem.id!!,
                        menuName = orderItem.name,
                        quantity = orderItem.quantity
                    )
                )
            } else {
                orderItem.status = OrderItemStatus.READY
                eventPublisher.publishEvent(
                    ServingRequestedEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = orderItem.id!!,
                        menuName = orderItem.name,
                        tableNumber = order.storeTable.tableNumber.toString()
                    )
                )
            }
        }
    }

    fun completeCookingItem(orderItemId: UUID) {
        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val item = orderItemRepository.findByIdWithMenuForUpdate(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.COOKED || item.status == OrderItemStatus.SERVED) return

        if (item.status != OrderItemStatus.COOKING) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리를 완료할 수 없는 상태입니다.")
        }

        item.completeCooking()

        eventPublisher.publishEvent(
            KitchenCookResolvedEvent(
                storeId = order.store.id!!,
                orderItemId = item.id!!,
                menuName = item.name
            )
        )

        eventPublisher.publishEvent(
            ServingRequestedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                orderItemId = item.id!!,
                menuName = item.name,
                tableNumber = order.storeTable.tableNumber.toString()
            )
        )
    }

    fun cancelOrder(orderId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val items = orderItemRepository.findAllByOrderIdForUpdate(orderId)

        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문은 취소할 수 없습니다.")
        }

        // served item 있으면 전체 취소 금지
        if (items.any { it.status == OrderItemStatus.SERVED }) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴가 있어 전체 취소가 불가능합니다. 개별 취소를 이용해주세요.")
        }

        order.cancel()
        items.forEach { item ->
            if (item.status != OrderItemStatus.CANCELED) {
                val beforeQty = item.quantity
                orderItemChangeRepository.save(
                    OrderItemChange(
                        orderItem = item,
                        type = OrderItemChangeType.CANCELED,
                        delta = beforeQty,
                        beforeQty = beforeQty,
                        afterQty = 0,
                        reason = null
                    )
                )
                item.cancelAll()
            }
        }
    }

    fun cancelOrderItem(orderItemId: UUID, request: OrderItemCancelRequest) {
        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val order = orderRepository.findByIdForUpdate(orderId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val item = orderItemRepository.findByIdWithMenuForUpdate(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.SERVED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 served 된 item은 cancel 못함. refund flow 써야 함.")
        }
        if (item.status == OrderItemStatus.CANCELED) return

        val previousStatus = item.status
        val beforeQty = item.quantity

        val change = orderItemChangeRepository.save(
            OrderItemChange(
                orderItem = item,
                type = OrderItemChangeType.CANCELED,
                delta = beforeQty,
                beforeQty = beforeQty,
                afterQty = 0,
                reason = null
            )
        )

        item.cancelAll()
        order.checkAndCompleteOrder()

        val storeId = order.store.id!!
        val tableNumber = order.storeTable.tableNumber
        val menuName = item.menu.name

        eventPublisher.publishEvent(
            HallOrderItemCanceledEvent(
                storeId = storeId,
                orderId = orderId,
                orderItemId = item.id!!,
                orderItemChangeId = change.id!!,
                tableNumber = tableNumber,
                menuName = menuName,
                previousStatus = previousStatus.toString()
            )
        )
        eventPublisher.publishEvent(
            KitchenOrderItemCanceledEvent(
                storeId = storeId,
                orderId = orderId,
                orderItemId = item.id!!,
                orderItemChangeId = change.id!!,
                tableNumber = tableNumber,
                menuName = menuName,
                previousStatus = previousStatus.toString()
            )
        )
    }

    fun changeOrderItemQtyByDelta(orderItemId: UUID, request: OrderItemQtyDeltaRequest) {
        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val order = orderRepository.findByIdForUpdate(orderId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val item = orderItemRepository.findByIdWithMenuForUpdate(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (request.delta == 0) return

        if (item.status == OrderItemStatus.SERVED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "served item은 qty change 못함. refund flow.")
        }
        if (item.status == OrderItemStatus.CANCELED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "canceled item은 qty change 못함.")
        }

        val previousStatus = item.status
        val beforeQty = item.quantity
        val afterQty = beforeQty + request.delta

        if (afterQty < 0) {
            throw BusinessException(ErrorCode.ORDER_NEGATIVE_QTY)
        }

        val changeType = when {
            request.delta > 0 -> OrderItemChangeType.INCREASED
            request.delta < 0 && afterQty > 0 -> OrderItemChangeType.DECREASED
            request.delta < 0 && afterQty == 0 -> OrderItemChangeType.CANCELED
            else -> throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "지원하지 않는 qty 변경")
        }

        val change = orderItemChangeRepository.save(
            OrderItemChange(
                orderItem = item,
                type = changeType,
                delta = abs(request.delta),
                beforeQty = beforeQty,
                afterQty = afterQty,
                reason = null
            )
        )

        when (changeType) {
            OrderItemChangeType.INCREASED -> item.applyIncrease(change.delta)
            OrderItemChangeType.DECREASED,
            OrderItemChangeType.CANCELED -> item.applyDecrease(change.delta)
        }

        order.checkAndCompleteOrder()

        val storeId = order.store.id!!
        val tableNumber = order.storeTable.tableNumber
        val menuName = item.menu.name

        when (changeType) {
            OrderItemChangeType.INCREASED -> {
                eventPublisher.publishEvent(
                    HallOrderItemIncreasedEvent(
                        storeId = storeId,
                        orderId = orderId,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        tableNumber = tableNumber,
                        menuName = menuName,
                        increasedQty = change.delta,
                        currentQty = item.quantity
                    )
                )
                eventPublisher.publishEvent(
                    KitchenOrderItemIncreasedEvent(
                        storeId = storeId,
                        orderId = orderId,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        tableNumber = tableNumber,
                        menuName = menuName,
                        increasedQty = change.delta,
                        currentQty = item.quantity
                    )
                )
            }

            OrderItemChangeType.DECREASED -> {
                eventPublisher.publishEvent(
                    HallOrderItemDecreasedEvent(
                        storeId = storeId,
                        orderId = orderId,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        tableNumber = tableNumber,
                        menuName = menuName,
                        decreasedQty = change.delta,
                        currentQty = item.quantity
                    )
                )
                eventPublisher.publishEvent(
                    KitchenOrderItemDecreasedEvent(
                        storeId = storeId,
                        orderId = orderId,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        tableNumber = tableNumber,
                        menuName = menuName,
                        decreasedQty = change.delta,
                        currentQty = item.quantity
                    )
                )
            }

            OrderItemChangeType.CANCELED -> {
                eventPublisher.publishEvent(
                    HallOrderItemCanceledEvent(
                        storeId = storeId,
                        orderId = orderId,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        tableNumber = tableNumber,
                        menuName = menuName,
                        previousStatus = previousStatus.toString()
                    )
                )
                eventPublisher.publishEvent(
                    KitchenOrderItemCanceledEvent(
                        storeId = storeId,
                        orderId = orderId,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        tableNumber = tableNumber,
                        menuName = menuName,
                        previousStatus = previousStatus.toString()
                    )
                )
            }
        }
    }

    fun completeServingItem(orderItemId: UUID) {
        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val item = orderItemRepository.findByIdWithOrderForUpdate(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.SERVED) return

        if (item.menu.requiresCooking) {
            if (item.status != OrderItemStatus.COOKED) {
                throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "서빙 완료할 수 없는 상태입니다.")
            }
        } else {
            if (item.status != OrderItemStatus.READY) {
                throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "서빙 완료할 수 없는 상태입니다.")
            }
        }

        item.completeServing()
        order.checkAndCompleteOrder()

        eventPublisher.publishEvent(
            HallServeResolvedEvent(
                storeId = order.store.id!!,
                orderItemId = item.id!!,
                tableNumber = order.storeTable.tableNumber.toString()
            )
        )
    }
}