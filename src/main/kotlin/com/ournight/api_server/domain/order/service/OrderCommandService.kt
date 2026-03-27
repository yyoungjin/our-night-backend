package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.pos.dto.OrderItemCancelRequest
import com.ournight.api_server.api.pos.dto.OrderItemDecreaseRequest
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import com.ournight.api_server.domain.notification.service.TableSummaryEventFactory
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.domain.OrderItemChange
import com.ournight.api_server.domain.order.domain.OrderItemChangeType
import com.ournight.api_server.domain.order.model.IssueActionType
import com.ournight.api_server.domain.order.model.IssueCase
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.IssueCaseRepository
import com.ournight.api_server.domain.order.repository.OrderItemChangeRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

@Service
@Transactional
class OrderCommandService(
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val orderItemChangeRepository: OrderItemChangeRepository,
    private val issueCaseRepository: IssueCaseRepository,
    private val eventPublisher: ApplicationEventPublisher,
    private val tableSummaryEventFactory: TableSummaryEventFactory,
) {

    fun notifyPaymentComplete(orderId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        if (order.status != OrderStatus.PENDING_PAYMENT) {
            throw BusinessException(
                ErrorCode.INVALID_ORDER_STATUS,
                "입금 확인 요청을 할 수 없는 상태입니다."
            )
        }

        order.markPaymentVerifying()

        eventPublisher.publishEvent(
            PaymentVerificationNeededEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                sessionId = order.session.id!!,
                tableId = order.table.id,
                tableNumber = order.table.tableNumber,
                tableOrderSequence = order.sessionOrderSequence,
                totalAmount = order.totalAmount,
                currentOrderStatus = order.status.name,
            )
        )
    }

    fun confirmOrder(orderId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        if (order.status == OrderStatus.CONFIRMED) return

        if (
            order.status != OrderStatus.PAYMENT_REQUESTED &&
            order.status != OrderStatus.PENDING_PAYMENT
        ) {
            throw BusinessException(
                ErrorCode.INVALID_ORDER_STATUS,
                "주문을 확정할 수 없는 상태입니다."
            )
        }

        val items = orderItemRepository.findAllByOrderIdWithMenu(orderId)

        order.confirm()

        eventPublisher.publishEvent(
            HallPaymentResolvedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                sessionId = order.session.id!!,
                tableId = order.table.id,
                tableNumber = order.table.tableNumber,
                totalAmount = order.totalAmount,
                currentOrderStatus = order.status.name,
            )
        )

        items.forEach { orderItem ->
            if (orderItem.status == OrderItemStatus.CANCELED) return@forEach
            if (orderItem.status != OrderItemStatus.WAITING) return@forEach

            if (orderItem.menu.requiresCooking) {
                orderItem.status = OrderItemStatus.COOKING

                eventPublisher.publishEvent(
                    CookingRequestedEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = orderItem.id!!,
                        sessionId = order.session.id!!,
                        tableId = order.table.id,
                        tableNumber = order.table.tableNumber,
                        menuId = orderItem.menu.id!!,
                        menuName = orderItem.name,
                        currentQty = orderItem.quantity,
                        requiresCooking = orderItem.menu.requiresCooking,
                        currentItemStatus = orderItem.status.name,
                        currentOrderStatus = order.status.name,
                        totalAmount = order.totalAmount,
                        tableOrderSequence = order.sessionOrderSequence,
                        orderedAt = order.orderedAt
                    )
                )
            } else {
                orderItem.status = OrderItemStatus.READY

                eventPublisher.publishEvent(
                    ServingRequestedEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = orderItem.id!!,
                        sessionId = order.session.id!!,
                        tableId = order.table.id,
                        tableNumber = order.table.tableNumber,
                        menuId = orderItem.menu.id!!,
                        menuName = orderItem.name,
                        currentQty = orderItem.quantity,
                        requiresCooking = orderItem.menu.requiresCooking,
                        currentItemStatus = orderItem.status.name,
                        totalAmount = order.totalAmount,
                        tableOrderSequence = order.sessionOrderSequence,
                        orderedAt = order.orderedAt,
                    )
                )
            }
        }
    }

    fun decreaseOrderItem(orderItemId: UUID, request: OrderItemDecreaseRequest) {
        val item = orderItemRepository.findByIdWithOrderAndMenu(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        val order = item.order

        if (order.status == OrderStatus.CANCELED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 취소된 주문입니다.")
        }
        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문입니다.")
        }

        item.ensureDecreasable()

        val previousStatus = item.status
        val beforeQty = item.quantity

        if (request.quantity <= 0) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "감소 수량은 1 이상이어야 합니다.")
        }
        if (request.quantity > beforeQty) {
            throw BusinessException(ErrorCode.ORDER_NEGATIVE_QTY)
        }

        val afterQty = beforeQty - request.quantity
        val changeType =
            if (afterQty == 0) OrderItemChangeType.CANCELED
            else OrderItemChangeType.DECREASED

        val change = orderItemChangeRepository.save(
            OrderItemChange(
                orderItem = item,
                type = changeType,
                delta = request.quantity,
                beforeQty = beforeQty,
                afterQty = afterQty,
                reason = request.reason
            )
        )

        item.applyDecrease(request.quantity)
        order.checkAndCompleteOrder()

        if (requiresIssue(previousStatus)) {
            createIssueCase(
                orderId = order.id!!,
                orderItemId = item.id!!,
                amount = item.price.multiply(request.quantity.toBigDecimal()),
                clientRequestId = request.clientRequestId,
                memo = buildIssueMemo(
                    action = if (changeType == OrderItemChangeType.CANCELED) "cancel" else "decrease",
                    previousStatus = previousStatus,
                    reason = request.reason
                )
            )
        }

        when (changeType) {
            OrderItemChangeType.DECREASED -> {
                eventPublisher.publishEvent(
                    HallOrderItemDecreasedEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        sessionId = order.session.id!!,
                        tableId = order.table.id,
                        tableNumber = order.table.tableNumber,
                        tableOrderSequence = order.sessionOrderSequence,
                        menuId = item.menu.id!!,
                        menuName = item.menu.name,
                        decreasedQty = request.quantity,
                        currentQty = item.quantity,
                        requiresCooking = item.menu.requiresCooking,
                        previousItemStatus = previousStatus.name,
                        currentItemStatus = item.status.name,
                    )
                )

                if (item.menu.requiresCooking) {
                    eventPublisher.publishEvent(
                        KitchenOrderItemDecreasedEvent(
                            storeId = order.store.id!!,
                            orderId = order.id!!,
                            orderItemId = item.id!!,
                            orderItemChangeId = change.id!!,
                            sessionId = order.session.id!!,
                            tableId = order.table.id,
                            tableNumber = order.table.tableNumber,
                            tableOrderSequence = order.sessionOrderSequence,
                            menuId = item.menu.id!!,
                            menuName = item.menu.name,
                            decreasedQty = request.quantity,
                            currentQty = item.quantity,
                            requiresCooking = item.menu.requiresCooking,
                            previousItemStatus = previousStatus.name,
                            currentItemStatus = item.status.name,
                        )
                    )
                }

            }

            OrderItemChangeType.CANCELED -> {
                eventPublisher.publishEvent(
                    HallOrderItemCanceledEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = item.id!!,
                        orderItemChangeId = change.id!!,
                        sessionId = order.session.id!!,
                        tableId = order.table.id,
                        tableNumber = order.table.tableNumber,
                        tableOrderSequence = order.sessionOrderSequence,
                        menuId = item.menu.id!!,
                        menuName = item.menu.name,
                        currentQty = item.quantity,
                        requiresCooking = item.menu.requiresCooking,
                        previousItemStatus = previousStatus.name,
                        currentItemStatus = item.status.name,
                    )
                )

                if (item.menu.requiresCooking) {
                    eventPublisher.publishEvent(
                        KitchenOrderItemCanceledEvent(
                            storeId = order.store.id!!,
                            orderId = order.id!!,
                            orderItemId = item.id!!,
                            orderItemChangeId = change.id!!,
                            sessionId = order.session.id!!,
                            tableId = order.table.id,
                            tableNumber = order.table.tableNumber,
                            tableOrderSequence = order.sessionOrderSequence,
                            menuId = item.menu.id!!,
                            menuName = item.menu.name,
                            currentQty = item.quantity,
                            requiresCooking = item.menu.requiresCooking,
                            previousItemStatus = previousStatus.name,
                            currentItemStatus = item.status.name,
                        )
                    )
                }

            }

        }

    }

    fun cancelOrderItem(orderItemId: UUID, request: OrderItemCancelRequest) {
        val item = orderItemRepository.findByIdWithOrderAndMenu(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        val order = item.order

        if (order.status == OrderStatus.CANCELED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 취소된 주문입니다.")
        }
        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문입니다.")
        }

        item.ensureCancelable()

        val previousStatus = item.status
        val beforeQty = item.quantity

        val change = orderItemChangeRepository.save(
            OrderItemChange(
                orderItem = item,
                type = OrderItemChangeType.CANCELED,
                delta = beforeQty,
                beforeQty = beforeQty,
                afterQty = 0,
                reason = request.reason
            )
        )

        item.cancelAll()
        order.checkAndCompleteOrder()

        if (requiresIssue(previousStatus)) {
            createIssueCase(
                orderId = order.id!!,
                orderItemId = item.id!!,
                amount = item.price.multiply(beforeQty.toBigDecimal()),
                clientRequestId = request.clientRequestId,
                memo = buildIssueMemo(
                    action = "cancel",
                    previousStatus = previousStatus,
                    reason = request.reason
                )
            )
        }

        eventPublisher.publishEvent(
            HallOrderItemCanceledEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                orderItemId = item.id!!,
                orderItemChangeId = change.id!!,
                sessionId = order.session.id!!,
                tableId = order.table.id,
                tableNumber = order.table.tableNumber,
                tableOrderSequence = order.sessionOrderSequence,
                menuId = item.menu.id!!,
                menuName = item.menu.name,
                currentQty = item.quantity,
                requiresCooking = item.menu.requiresCooking,
                previousItemStatus = previousStatus.name,
                currentItemStatus = item.status.name,
            )
        )

        if (item.menu.requiresCooking) {
            eventPublisher.publishEvent(
                KitchenOrderItemCanceledEvent(
                    storeId = order.store.id!!,
                    orderId = order.id!!,
                    orderItemId = item.id!!,
                    orderItemChangeId = change.id!!,
                    sessionId = order.session.id!!,
                    tableId = order.table.id,
                    tableNumber = order.table.tableNumber,
                    tableOrderSequence = order.sessionOrderSequence,
                    menuId = item.menu.id!!,
                    menuName = item.menu.name,
                    currentQty = item.quantity,
                    requiresCooking = item.menu.requiresCooking,
                    previousItemStatus = previousStatus.name,
                    currentItemStatus = item.status.name,
                )
            )
        }

        publishTableSummary(order.table.id!!)
    }

    fun cancelOrder(orderId: UUID, reason: String?, clientRequestId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId)
            ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val items = orderItemRepository.findAllByOrderIdForUpdate(orderId)

        if (order.status == OrderStatus.COMPLETED || order.status == OrderStatus.CANCELED) {
            throw BusinessException(
                ErrorCode.INVALID_ORDER_STATUS,
                "이미 완료되었거나 취소된 주문입니다."
            )
        }

        if (items.any { it.status == OrderItemStatus.SERVED }) {
            throw BusinessException(
                ErrorCode.INVALID_ORDER_STATUS,
                "이미 서빙된 메뉴가 있어 전체 취소가 불가능합니다. 개별 환불 flow를 이용해주세요."
            )
        }

        items.forEach { item ->
            if (item.status == OrderItemStatus.CANCELED) return@forEach

            val previousStatus = item.status
            val beforeQty = item.quantity

            orderItemChangeRepository.save(
                OrderItemChange(
                    orderItem = item,
                    type = OrderItemChangeType.CANCELED,
                    delta = beforeQty,
                    beforeQty = beforeQty,
                    afterQty = 0,
                    reason = reason
                )
            )

            item.cancelAll()

            if (requiresIssue(previousStatus)) {
                createIssueCase(
                    orderId = order.id!!,
                    orderItemId = item.id!!,
                    amount = item.price.multiply(beforeQty.toBigDecimal()),
                    clientRequestId = clientRequestId,
                    memo = buildIssueMemo(
                        action = "order cancel",
                        previousStatus = previousStatus,
                        reason = reason
                    )
                )
            }
        }

        order.cancel()

        publishTableSummary(order.table.id!!)
    }

    fun completeCookingItem(orderItemId: UUID) {
        val item = orderItemRepository.findByIdWithOrderAndMenu(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        val order = item.order

        if (order.status == OrderStatus.CANCELED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 취소된 주문입니다.")
        }
        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문입니다.")
        }

        if (item.status == OrderItemStatus.COOKED || item.status == OrderItemStatus.SERVED) return

        if (item.status != OrderItemStatus.COOKING) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리를 완료할 수 없는 상태입니다.")
        }

        item.completeCooking()

        eventPublisher.publishEvent(
            KitchenCookResolvedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                orderItemId = item.id!!,
                sessionId = order.session.id!!,
                tableId = order.table.id,
                tableNumber = order.table.tableNumber,
                menuId = item.menu.id!!,
                menuName = item.name,
                currentQty = item.quantity,
                requiresCooking = item.menu.requiresCooking,
                previousItemStatus = OrderItemStatus.COOKING.name,
                currentItemStatus = item.status.name,
            )
        )

        eventPublisher.publishEvent(
            ServingRequestedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                orderItemId = item.id!!,
                sessionId = order.session.id!!,
                tableId = order.table.id,
                tableNumber = order.table.tableNumber,
                menuId = item.menu.id!!,
                menuName = item.name,
                currentQty = item.quantity,
                requiresCooking = item.menu.requiresCooking,
                tableOrderSequence = order.sessionOrderSequence,
                orderedAt = order.orderedAt,
                totalAmount = order.totalAmount,
            )
        )
    }

    fun completeServingItem(orderItemId: UUID) {
        val item = orderItemRepository.findByIdWithOrderAndMenu(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        val order = item.order

        if (order.status == OrderStatus.CANCELED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 취소된 주문입니다.")
        }
        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문입니다.")
        }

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
                orderId = order.id!!,
                orderItemId = item.id!!,
                sessionId = order.session.id!!,
                tableId = order.table.id,
                tableNumber = order.table.tableNumber,
                menuId = item.menu.id!!,
                menuName = item.name,
                currentQty = item.quantity,
                requiresCooking = item.menu.requiresCooking,
            )
        )
    }

    private fun requiresIssue(status: OrderItemStatus): Boolean {
        return status == OrderItemStatus.COOKING ||
                status == OrderItemStatus.COOKED ||
                status == OrderItemStatus.READY
    }

    private fun createIssueCase(
        orderId: UUID,
        orderItemId: UUID,
        amount: BigDecimal,
        clientRequestId: UUID,
        memo: String?
    ) {
        val issueCase = IssueCase(
            orderId = orderId,
            orderItemId = orderItemId,
            amount = amount,
            clientRequestId = clientRequestId
        )
        issueCase.addAction(IssueActionType.REQUESTED, memo)
        issueCaseRepository.save(issueCase)
    }

    private fun buildIssueMemo(
        action: String,
        previousStatus: OrderItemStatus,
        reason: String?
    ): String {
        return if (reason.isNullOrBlank()) {
            "action=$action, previousStatus=${previousStatus.name}"
        } else {
            "action=$action, previousStatus=${previousStatus.name}, reason=$reason"
        }
    }

    private fun publishTableSummary(tableId: UUID) {
        eventPublisher.publishEvent(tableSummaryEventFactory.create(tableId))
    }
}