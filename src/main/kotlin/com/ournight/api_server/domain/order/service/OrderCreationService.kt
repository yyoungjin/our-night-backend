package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.pos.dto.CreateHallOrderRequest
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.CartItem
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.model.OutOfStockException
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.session.service.SessionService
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class OrderCreationService(
    private val orderRepository: OrderRepository,
    private val sessionService: SessionService,
    private val storeMenuRepository: StoreMenuRepository,
    private val storeTimeSlotService: StoreTimeSlotService,
    private val tableSessionRepository: TableSessionRepository,
    private val passRepository: PassRepository,
    private val sessionParticipantRepository: SessionParticipantRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    fun createOrderFromCart(
        tableId: UUID,
        userId: UUID,
        commitId: UUID,
        items: List<CartItem>,
        cartVersion: Int
    ): UUID {
        val session = tableSessionRepository.findActiveSessionByTableId(tableId)
            ?: throw BusinessException(ErrorCode.ACTIVE_SESSION_NOT_FOUND)

        val storeId = session.table.store.id!!
        val activeSlot = storeTimeSlotService.getActiveSlot(storeId)
        val pass = passRepository.findByUserIdAndTimeSlotId(userId, activeSlot.id!!)
            ?: throw BusinessException(ErrorCode.PASS_NOT_FOUND)

        if (!pass.isOrderable()) {
            throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE)
        }

        val participant = sessionParticipantRepository.findBySessionIdAndPassId(session.id!!, pass.id!!)
        if (participant == null) {
            throw BusinessException(ErrorCode.FORBIDDEN_USER_IN_SESSION)
        }

        val menuIds = items.map { it.menuId }

        val unavailableMenuIds = storeMenuRepository.findUnavailableMenuIds(storeId, menuIds)
        if (unavailableMenuIds.isNotEmpty()) {
            throw OutOfStockException(unavailableMenuIds)
        }

        val menus = storeMenuRepository.findAllByIds(menuIds)
        val menuMap = menus.associateBy { it.id }

        session.nextOrderSeq()

        val order = Order(
            session = session,
            commitId = commitId,
            cartVersion = cartVersion,
            status = OrderStatus.PENDING_PAYMENT,
            sessionOrderSequence = session.currentOrderSequence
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
                tableNumber = savedOrder.session.table.tableNumber.toString(),
                totalAmount = savedOrder.totalAmount
            )
        )

        return savedOrder.id!!
    }

    fun createHallOrder(storeId: UUID, request: CreateHallOrderRequest): UUID {

        if (request.items.isEmpty()) {
            throw BusinessException(ErrorCode.INVALID_ORDER_ITEM)
        }
        request.items.forEach {
            if (it.quantity <= 0) {
                throw BusinessException(ErrorCode.INVALID_ORDER_ITEM)
            }
        }

        val session = sessionService.getOrCreateActiveSession(request.tableId)
        if (session.table.store.id != storeId) {
            throw BusinessException(ErrorCode.TABLE_NOT_FOUND)
        }

        val menuIds = request.items.map { it.menuId }.distinct()

        val unavailableMenuIds = storeMenuRepository.findUnavailableMenuIds(storeId, menuIds)
        if (unavailableMenuIds.isNotEmpty()) {
            throw OutOfStockException(unavailableMenuIds)
        }

        val menus = storeMenuRepository.findAllByStoreIdAndIds(storeId, menuIds)
        if (menus.size != menuIds.size) {
            throw BusinessException(ErrorCode.INVALID_ORDER_ITEM)
        }

        val menuMap = menus.associateBy { it.id }

        val nextSeq = session.nextOrderSeq()

        val order = Order(
            session = session,
            commitId = request.clientRequestId,
            cartVersion = 0,
            status = OrderStatus.CONFIRMED,
            sessionOrderSequence = nextSeq
        )


        request.items.forEach { reqItem ->
            val menu = menuMap[reqItem.menuId]
                ?: throw BusinessException(ErrorCode.INVALID_ORDER_ITEM)

            val orderItem = OrderItem(
                order = order,
                menu = menu,
                quantity = reqItem.quantity,
                price = menu.salePrice,
                name = menu.name,
                status = OrderItemStatus.WAITING
            )
            order.addOrderItem(orderItem)
        }

        val savedOrder = orderRepository.save(order)

        return savedOrder.id!!
    }
}