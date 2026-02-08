package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.customer.dto.OrderItemResponse
import com.ournight.api_server.api.customer.dto.OrderResponse
import com.ournight.api_server.api.pos.dto.HallPaymentResponse
import com.ournight.api_server.api.pos.dto.HallServingResponse
import com.ournight.api_server.api.pos.dto.KitchenItemResponse
import com.ournight.api_server.api.pos.dto.KitchenOrderGroupResponse
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.OrderItemCanceledEvent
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
import org.springframework.data.redis.core.StringRedisTemplate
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
    private val storeTableService: StoreTableService,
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


    @Transactional
    fun getOrders(

    ) {

    }

    @Transactional(readOnly = true)
    fun getKitchenPendingItems(storeId: UUID): List<KitchenOrderGroupResponse> {
        val statuses = listOf(OrderItemStatus.READY, OrderItemStatus.COOKING)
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
        // 타겟 상태: COOKED (조리완료 = 서빙대기)
        val items = orderItemRepository.findAllByStoreIdAndStatus(storeId, OrderItemStatus.COOKED)

        return items.map { item ->
            HallServingResponse(
                orderItemId = item.id!!,
                menuName = item.name,
                quantity = item.quantity,
                tableNumber = item.order.storeTable.tableNumber,
                status = item.status.name
            )
        }
    }

    fun cancelOrder(orderId: UUID) {
        val order = orderRepository.findById(orderId)
            .orElseThrow { BusinessException(ErrorCode.ORDER_NOT_FOUND) }

        if (order.status == OrderStatus.COMPLETED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문은 취소할 수 없습니다.")
        }

        order.cancel()
    }


    fun notifyPaymentComplete(orderId: UUID, userId: UUID) {
        val order = orderRepository.findById(orderId)
            .orElseThrow { BusinessException(ErrorCode.ORDER_NOT_FOUND) }

        if (order.status != OrderStatus.PENDING_PAYMENT) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "입금 확인 요청을 할 수 없는 상태입니다.")
        }

        // [검증] 이 주문의 테이블에 해당 유저가 접근 권한이 있는지 확인
        storeTableService.validateTableAccess(order.storeTable.id!!, userId)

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
        val order = orderRepository.findById(orderId)
            .orElseThrow { BusinessException(ErrorCode.ORDER_NOT_FOUND) }

        if (order.status == OrderStatus.CONFIRMED) return

        order.confirmOrder()

        eventPublisher.publishEvent(
            HallPaymentResolvedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                tableNumber = order.storeTable.tableNumber.toString()
            )
        )

        order.orderItems.forEach { item ->
            if (item.status == OrderItemStatus.COOKING) {
                // 조리 메뉴 -> 주방 알림 (Kitchen Queue OPEN)
                eventPublisher.publishEvent(
                    CookingRequestedEvent(
                        storeId = order.store.id!!,
                        orderId = order.id!!,
                        orderItemId = item.id!!,
                        menuName = item.name,
                        quantity = item.quantity
                    )
                )
            } else if (item.status == OrderItemStatus.READY) {
                // 비조리 메뉴 -> 홀 서빙 알림 즉시 발생 (Hall Serve Queue OPEN)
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
        }

    }

    fun cancelOrderItem(orderItemId: UUID, reason: String) {
        val item = orderItemRepository.findByIdWithOrder(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.SERVED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴는 취소할 수 없습니다. 환불 프로세스를 이용하세요.")
        }

        val previousStatus = item.status
        item.updateStatus(OrderItemStatus.CANCELED) // 상태 변경

        // 주문 전체 상태 재계산 (모두 CANCELED 되면 Order도 CANCELED)
        item.order.checkAndCompleteOrder()

        // [알림 처리] SUPERSEDED 이벤트 발행 (취소되었으므로 기존 알림 무효화)
        // 주방이나 홀 서빙 대기열에서 해당 아이템을 제거하기 위함
        eventPublisher.publishEvent(
            OrderItemCanceledEvent(
                storeId = item.order.store.id!!,
                orderItemId = item.id!!,
                previousStatus = previousStatus.name
            )
        )

        // TODO: RefundWork 생성 등 후속 Host Work 처리 로직 호출
    }

    fun startCookingItem(orderItemId: UUID) {
        val item = orderItemRepository.findById(orderItemId)
            .orElseThrow { BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND) }
        if (item.status == OrderItemStatus.COOKING) return
        if (item.status != OrderItemStatus.READY) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리를 시작할 수 없는 상태입니다.")
        }
        item.startCooking()
    }

    fun completeCookingItem(orderItemId: UUID) {
        val item = orderItemRepository.findById(orderItemId)
            .orElseThrow { BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND) }

        if (item.status == OrderItemStatus.COOKED || item.status == OrderItemStatus.SERVED) return

        if (item.status != OrderItemStatus.COOKING) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리를 완료할 수 없는 상태입니다.")
        }

        item.completeCooking()

        val order = item.order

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
    @Retryable(
        value = [ObjectOptimisticLockingFailureException::class],
        maxAttempts = 3,
        backoff = Backoff(delay = 50)
    )
    fun completeServingItem(orderItemId: UUID) {

        val item = orderItemRepository.findByIdWithOrder(orderItemId)
            ?: throw BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND)

        if (item.status == OrderItemStatus.SERVED) return
        if (item.status != OrderItemStatus.COOKED) {
            throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "서빙 완료할 수 없는 상태입니다.")
        }

        // 1. 아이템 상태 변경 (SERVED)
        item.completeServing()

        // 2. 부모 주문(Order)의 상태 체크 (전체 완료 여부)
        val order = item.order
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