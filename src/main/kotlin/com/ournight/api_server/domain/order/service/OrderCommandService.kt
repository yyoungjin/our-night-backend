package com.ournight.api_server.domain.order.service

import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.MenuStatus
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.retry.annotation.Backoff
import org.springframework.retry.annotation.Retryable
import org.springframework.transaction.annotation.Transactional
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.Duration
import java.util.UUID

@Service
@Transactional
class OrderCommandService(
    private val cartService: CartService,
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeTableService: StoreTableService,
    private val storeMenuRepository: StoreMenuRepository,
    private val eventPublisher: ApplicationEventPublisher,
    private val redisTemplate: StringRedisTemplate,
) {

    fun createOrderFromCart(userId: UUID, tableId: UUID, storeId: UUID): UUID {

        val lockKey = "order:lock:$tableId"
        val acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "locked", Duration.ofSeconds(5))
        if (acquired != true) {
            throw IllegalStateException("현재 다른 사용자가 주문을 처리 중입니다. 잠시 후 다시 시도해주세요.")
        }
        try {
            // TODO: [Pass 검증] 유저가 유효한 입장권을 가지고 있는지 확인 (PassService 호출)
            // validateUserPass(userId)

            // 이 유저가 이 테이블에 앉아있는 유저인지 + 세션 만료 확인
            storeTableService.validateOrOccupy(tableId, userId)

            // 1. [Cart 조회] Redis에서 장바구니 조회
            val cartDto = cartService.getCart(tableId)
            if (cartDto.items.isEmpty()) {
                throw IllegalArgumentException("장바구니가 비어있어 주문할 수 없습니다.")
            }

            // 2. [Store & Table 검증]
            storeTableService.validateTableStatusForOrder(tableId)

            val storeTable = storeTableRepository.findById(tableId).get()
            if (storeTable.store.id != storeId) {
                throw IllegalArgumentException("잘못된 매장 요청입니다.")
            }

            // 3. [Price & Stock Verification]
            // 장바구니에 담긴 시점의 가격/상태와 현재 DB 상태 비교 (중요!)
            val menuIds = cartDto.items.map { it.menuId }.distinct()
            val dbMenus = storeMenuRepository.findAllById(menuIds).associateBy { it.id }

            var calculatedTotalAmount = BigDecimal.ZERO
            val orderItems = mutableListOf<OrderItem>()

            // Order 객체 생성 (아직 저장 안함)
            val order = Order(
                userId = userId,
                store = storeTable.store,
                storeTable = storeTable,
                status = OrderStatus.PENDING_PAYMENT
            )

            cartDto.items.forEach { cartItem ->
                val dbMenu = dbMenus[cartItem.menuId]
                    ?: throw IllegalArgumentException("메뉴 정보가 변경되었습니다(삭제됨). 장바구니를 새로고침 해주세요.")

                // A. 품절 체크
                if (dbMenu.status != MenuStatus.ON_SALE) {
                    throw IllegalStateException("메뉴 '${dbMenu.name}'은(는) 현재 주문할 수 없는 상태(${dbMenu.status})입니다.")
                }

                // B. 가격 변동 체크 (Redis Cart Price vs DB Price)
                // 정책: 가격이 다르면 주문 거부 -> 사용자에게 재담기 유도
                if (cartItem.price.compareTo(dbMenu.salePrice) != 0) {
                    throw IllegalStateException("메뉴 '${dbMenu.name}'의 가격이 변경되었습니다. 장바구니를 비우고 다시 담아주세요.")
                }

                // 총액 계산
                val lineTotal = dbMenu.salePrice.multiply(BigDecimal(cartItem.quantity))
                calculatedTotalAmount = calculatedTotalAmount.add(lineTotal)

                // OrderItem 생성
                val orderItem = OrderItem(
                    order = order,
                    menu = dbMenu,
                    quantity = cartItem.quantity,
                    name = dbMenu.name,
                    price = dbMenu.salePrice
                )
                orderItems.add(orderItem)
            }

            // 4. [주문 저장]
            order.addOrderItems(orderItems) // 연관관계 편의 메서드 가정
            order.totalAmount = calculatedTotalAmount
            val savedOrder = orderRepository.save(order)

            // 5. [장바구니 비우기]
            // 주문이 정상적으로 DB에 들어갔을 때만 Redis 장바구니 삭제
            cartService.clearCart(tableId, storeId, System.currentTimeMillis())

            return savedOrder.id!!

        } finally {
            // 락 해제
            redisTemplate.delete(lockKey)
        }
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