package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.customer.dto.OrderItemResponse
import com.ournight.api_server.api.customer.dto.OrderResponse
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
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
    private val cartServiceImpl: CartServiceImpl,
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
                name = menu.name    // DB
            )
            order.addOrderItem(orderItem)
        }

        val savedOrder = orderRepository.save(order)

        return savedOrder.id!!
    }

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

    fun notifyPaymentComplete(orderId: UUID, userId: UUID) {
        val order = orderRepository.findById(orderId)
            .orElseThrow { IllegalArgumentException("주문을 찾을 수 없습니다.") }

        if (order.status != OrderStatus.PENDING_PAYMENT) {
            throw IllegalStateException("입금 확인 요청을 할 수 없는 상태입니다.")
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
            .orElseThrow { IllegalArgumentException("주문을 찾을 수 없습니다.") }

        if (order.status == OrderStatus.CONFIRMED) return

        order.confirmOrder()

        eventPublisher.publishEvent(
            HallPaymentResolvedEvent(
                storeId = order.store.id!!,
                orderId = order.id!!,
                tableNumber = order.storeTable.tableNumber.toString()
            )
        )

        val cookItems = order.orderItems.filter { it.status == OrderItemStatus.READY }
        cookItems.forEach { item ->
            eventPublisher.publishEvent(
                CookingRequestedEvent(
                    storeId = order.store.id!!,
                    orderId = order.id!!,
                    orderItemId = item.id!!,
                    menuName = item.name,
                    quantity = item.quantity
                )
            )
        }

    }

    fun startCookingItem(orderItemId: UUID) {
        val item = orderItemRepository.findById(orderItemId)
            .orElseThrow { IllegalArgumentException("주문 항목을 찾을 수 없습니다.") }
        if (item.status == OrderItemStatus.COOKING) return
        if (item.status != OrderItemStatus.READY) {
            throw IllegalStateException("조리를 시작할 수 없는 상태입니다.")
        }
        item.startCooking()
    }

    fun completeCookingItem(orderItemId: UUID) {
        val item = orderItemRepository.findById(orderItemId)
            .orElseThrow { IllegalArgumentException("주문 항목을 찾을 수 없습니다.") }

        if (item.status == OrderItemStatus.COOKED || item.status == OrderItemStatus.SERVED) return

        if (item.status != OrderItemStatus.COOKING) {
            throw IllegalStateException("조리를 완료할 수 없는 상태입니다.")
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
            ?: throw IllegalArgumentException("항목을 찾을 수 없습니다.")

        if (item.status == OrderItemStatus.SERVED) return
        if (item.status != OrderItemStatus.COOKED) {
            throw IllegalStateException("서빙 완료할 수 없는 상태입니다.")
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