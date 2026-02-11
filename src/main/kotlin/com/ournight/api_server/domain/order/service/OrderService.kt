package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.pos.dto.HallPaymentResponse
import com.ournight.api_server.api.pos.dto.HallServingResponse
import com.ournight.api_server.api.pos.dto.KitchenItemResponse
import com.ournight.api_server.api.pos.dto.KitchenOrderGroupResponse
import com.ournight.api_server.api.pos.dto.OrderItemCancelRequest
import com.ournight.api_server.api.pos.dto.OrderItemQtyDeltaRequest
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemQtyChangedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemQtyChangedEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.CartItem
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.model.OutOfStockException
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.retry.annotation.Backoff
import org.springframework.retry.annotation.Retryable
import org.springframework.transaction.annotation.Transactional
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@Transactional
class OrderService(
    private val orderRepository: OrderRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeMenuRepository: StoreMenuRepository,
    private val eventPublisher: ApplicationEventPublisher,
    private val orderItemRepository: OrderItemRepository,
    private val storeRepository: StoreRepository
) {

    @Transactional
    fun createOrderFromCart(
            tableId: UUID,
            userId: UUID,
            commitId: UUID,
            items: List<CartItem>,
            cartVersion: Int
    ): UUID {
        val menuIds = items.map { it.menuId }
        val storeId = storeTableRepository.findById(tableId)
            .orElseThrow{ IllegalStateException("Table not found") }
            .store.id!!

        // 재고/판매 가능 여부 검증
        val unavailableMenuIds = storeMenuRepository.findUnavailableMenuIds(storeId, menuIds)
        if (unavailableMenuIds.isNotEmpty()) {
            throw OutOfStockException(unavailableMenuIds)
        }

        val storeRef = storeRepository.getReferenceById(storeId)
        val tableRef = storeTableRepository.getReferenceById(tableId)

        val menus = storeMenuRepository.findAllByIds(menuIds)
        val menuMap = menus.associateBy { it.id }

        val order = Order(
            store = storeRef,
            storeTable = tableRef,
            userId = userId,
            commitId = commitId,
            cartVersion = cartVersion,
            status = OrderStatus.PENDING_PAYMENT
        )

        items.forEach { cartItem ->
            val menu = menuMap[cartItem.menuId]
                ?: throw IllegalStateException("Menu not found: ${cartItem.menuId}")

            val orderItem = OrderItem(
                order = order,
                menu = menu,
                quantity = cartItem.qty,
                price = menu.salePrice, // DB
                name = menu.name,   // DB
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


    @Transactional(readOnly = true)
    fun getKitchenPendingItems(storeId: UUID): List<KitchenOrderGroupResponse> {
        val statuses = listOf(OrderItemStatus.COOKING, OrderItemStatus.COOKED)
        val items = orderItemRepository.findAllByStoreIdAndStatusIn(storeId, statuses)

        return items.groupBy { it.order.id!! }
            .map { (orderId, orderItems) ->
                val representativeOrder = orderItems.first().order
                KitchenOrderGroupResponse(
                    orderId = orderId,
                    tableNumber = representativeOrder.storeTable.tableNumber,
                    orderedAt = representativeOrder.orderedAt,
                    items = orderItems.map { item ->
                        KitchenItemResponse(
                            orderItemId = item.id!!,
                            menuName = item.name,
                            quantity = item.quantity,
                            status = item.status.name
                        )
                    }
                )
            }
            .sortedBy { it.orderedAt } // 먼저 들어온 주문 우선 정렬
    }

    @Transactional(readOnly = true)
    fun getPendingPaymentOrders(storeId: UUID): List<HallPaymentResponse> {
        // 타겟 상태: PENDING_PAYMENT
        val orders = orderRepository.findAllByStoreIdAndStatus(storeId, OrderStatus.PENDING_PAYMENT)

        return orders.map { order ->
            HallPaymentResponse(
                orderId = order.id!!,
                tableNumber = order.storeTable.tableNumber,
                totalAmount = order.totalAmount,
                status = order.status.name
            )
        }
    }

    @Transactional(readOnly = true)
    fun getServingPendingItems(storeId: UUID): List<HallServingResponse> {
        val statuses = listOf(OrderItemStatus.READY, OrderItemStatus.COOKED)
        val items = orderItemRepository.findAllByStoreIdAndStatusIn(storeId, statuses)

        return items.map { item ->
            HallServingResponse(
                orderItemId = item.id!!,
                menuName = item.name,
                quantity = item.quantity,
                tableNumber = item.order.storeTable.tableNumber,
                status = item.status.name,
                requiresCooking = item.menu.requiresCooking
            )
        }
    }

    @Transactional
    fun notifyPaymentComplete(orderId: UUID, userId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        if (order.status != OrderStatus.PENDING_PAYMENT) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "입금 확인 요청을 할 수 없는 상태입니다.")
        }

        // todo: [검증] 이 주문의 테이블에 해당 유저가 접근 권한이 있는지 확인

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

    @Transactional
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

        //orderItem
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

    @Transactional
    fun completeCookingItem(orderItemId: UUID) {

        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val item = orderItemRepository.findByIdWithMenuForUpdate(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.COOKED || item.status == OrderItemStatus.SERVED) return

        if (item.status != OrderItemStatus.COOKING) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리를 완료할 수 없는 상태입니다.")
        }

        item.completeCooking()

        // 1) kitchen resolve: kitchen list에서 제거
        eventPublisher.publishEvent(
            KitchenCookResolvedEvent(
                storeId = order.store.id!!,
                orderItemId = item.id!!,
                menuName = item.name
            )
        )
        // 2) hall create: serve 요청 생성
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


    @Transactional
    fun cancelOrder(orderId: UUID) {
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val items = orderItemRepository.findAllByOrderIdForUpdate(orderId)

        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문은 취소할 수 없습니다.")
        }

        order.cancel()

        // 이미 서빙된 항목이 있는지 체크
        val hasServedItem = items.any { it.status == OrderItemStatus.SERVED }
        if (hasServedItem) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴가 있어 전체 취소가 불가능합니다. 개별 취소를 이용해주세요.")
        }

        // 하위 아이템 모두 취소 처리
        items.forEach {
            if (it.status != OrderItemStatus.CANCELED) {
                it.cancel()
            }
        }
    }


    @Transactional
    fun cancelOrderItem(orderItemId: UUID, request: OrderItemCancelRequest) {

        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)

        val item = orderItemRepository.findByIdWithMenuForUpdate(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.SERVED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 served 된 item은 cancel 못함. refund flow 써야 함.")
        }
        if (item.status == OrderItemStatus.CANCELED) return

        val previousStatus = item.status
        val previousQty = item.quantity

        item.cancel() // status = CANCELED, quantity = 0 (entity에서 보장 추천)
        order.checkAndCompleteOrder()

        val storeId = order.store.id!!
        val tableNumber = order.storeTable.tableNumber
        val menuName = item.menu.name

        eventPublisher.publishEvent(
            HallOrderItemCanceledEvent(storeId, orderId, item.id!!, tableNumber, menuName, previousStatus.toString())
        )
        eventPublisher.publishEvent(
            KitchenOrderItemCanceledEvent(storeId, orderId, item.id!!, tableNumber, menuName, previousStatus.toString())
        )

        // TODO: 이슈 생성(request.reason기반) 후속 Host Work 처리 로직 호출
    }

    @Transactional
    fun changeOrderItemQtyByDelta(orderItemId: UUID, request: OrderItemQtyDeltaRequest) {
        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val item = orderItemRepository.findByIdWithMenuForUpdate(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.SERVED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "served item은 qty change 못함. refund flow.")
        }
        if (item.status == OrderItemStatus.CANCELED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "canceled item은 qty change 못함.")
        }

        val previousQty = item.quantity
        val newQty = previousQty + request.delta
        if (newQty < 0) throw BusinessException(ErrorCode.ORDER_NEGATIVE_QTY)
        val storeId = order.store.id!!
        val tableNumber = order.storeTable.tableNumber
        val menuName = item.menu.name
        val previousStatus = item.status

        if (newQty == 0) {
            item.cancel()
            order.checkAndCompleteOrder()

            eventPublisher.publishEvent(
                HallOrderItemCanceledEvent(storeId, orderId, item.id!!, tableNumber, menuName, previousStatus.toString())
            )
            eventPublisher.publishEvent(
                KitchenOrderItemCanceledEvent(storeId, orderId, item.id!!, tableNumber, menuName, previousStatus.toString())
            )
            return
        }

        item.quantity = newQty
        order.checkAndCompleteOrder()

        eventPublisher.publishEvent(
            HallOrderItemQtyChangedEvent(storeId, orderId, item.id!!, tableNumber, menuName, previousQty, newQty)
        )
        eventPublisher.publishEvent(
            KitchenOrderItemQtyChangedEvent(storeId, orderId, item.id!!, tableNumber, menuName, previousQty, newQty)
        )
    }

    @Transactional
    fun completeServingItem(orderItemId: UUID) {
        val orderId = orderItemRepository.findOrderIdByOrderItemId(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val order = orderRepository.findByIdForUpdate(orderId) ?: throw BusinessException(ErrorCode.ORDER_NOT_FOUND)
        val item = orderItemRepository.findByIdWithOrderForUpdate(orderItemId) ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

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

        // 1. 아이템 상태 변경 (SERVED)
        item.completeServing()

        // 2. 부모 주문(Order)의 상태 체크 (전체 완료 여부)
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