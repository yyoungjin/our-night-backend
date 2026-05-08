package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.customer.dto.UserOrderItemResponse
import com.ournight.api_server.api.customer.dto.UserOrderResponse
import com.ournight.api_server.api.pos.dto.HallPaymentResponse
import com.ournight.api_server.api.pos.dto.HallServingResponse
import com.ournight.api_server.api.pos.dto.OrderItemInRoundResponse
import com.ournight.api_server.api.pos.dto.OrderRoundResponse
import com.ournight.api_server.api.pos.dto.PosOrderViewMode
import com.ournight.api_server.api.pos.dto.PosTableOrderDetailResponse
import com.ournight.api_server.api.pos.dto.PosTableOrderSummaryListResponse
import com.ournight.api_server.domain.order.model.IssueStatus
import com.ournight.api_server.domain.order.model.OrderCursor
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.IssueRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.order.view.HallOrderCard
import com.ournight.api_server.domain.order.view.HallOrderItem
import com.ournight.api_server.domain.order.view.HallOrderListResult
import com.ournight.api_server.domain.order.view.KitchenOrderCard
import com.ournight.api_server.domain.order.view.KitchenOrderItem
import com.ournight.api_server.domain.order.view.KitchenOrderListResult
import com.ournight.api_server.api.pos.mapper.PosOrderAssembler
import com.ournight.api_server.api.pos.mapper.PosSessionTime
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@Service
@Transactional(readOnly = true)
class OrderQueryService(
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val tableSessionRepository: TableSessionRepository,
    private val storeTableRepository: StoreTableRepository,
    private val issueRepository: IssueRepository,
    private val storeTimeSlotService: StoreTimeSlotService,
    private val clock: Clock,
) {
    private val LIVE_SESSION_STATUSES = listOf(
        SessionStatus.ACTIVE,
        SessionStatus.TIME_OVER,
    )

    private fun operationalTimeSlotIds(storeId: UUID): List<UUID> {
        val activeSlotId = storeTimeSlotService.findActiveSlotOrNull(storeId)?.id
        val liveSlotIds = tableSessionRepository.findAllActiveSessionsByStoreId(storeId)
            .mapNotNull { it.timeSlot.id }

        return (listOfNotNull(activeSlotId) + liveSlotIds).distinct()
    }


    fun listUserOrders(userId: UUID, storeId: UUID): List<UserOrderResponse> {
        val orders = orderRepository.findUserOrders(userId, storeId)
        if (orders.isEmpty()) return emptyList()

        val orderIds = orders.mapNotNull { it.id }
        val itemsByOrderId = orderItemRepository.findAllByOrderIdIn(orderIds)
            .groupBy { it.order.id!! }

        return orders.map { order ->
            UserOrderResponse(
                orderId = order.id!!,
                sessionId = order.session.id!!,
                storeId = order.session.table.store.id!!,
                tableNumber = order.session.table.tableNumber,
                totalAmount = order.totalAmount,
                status = order.status,
                orderedAt = order.orderedAt,
                items = itemsByOrderId[order.id!!]
                    ?.map { item ->
                        val lineTotal = item.price.multiply(BigDecimal.valueOf(item.quantity.toLong()))
                        UserOrderItemResponse(
                            menuId = item.menu.id!!,
                            menuName = item.name,
                            quantity = item.quantity,
                            unitPrice = item.price,
                            lineTotal = lineTotal,
                        )
                    }
                    ?: emptyList()
            )
        }
    }

    fun listKitchenOrders(
        storeId: UUID,
        status: OrderStatus,
        cursor: OrderCursor?,
        limit: Int,
    ): KitchenOrderListResult {
        val timeSlotIds = operationalTimeSlotIds(storeId)

        val fetched = orderRepository.findKitchenOrdersPage(
            storeId = storeId,
            status = status,
            timeSlotIds = timeSlotIds,
            cursor = cursor,
            limitPlusOne = limit + 1
        )

        val hasNext = fetched.size > limit
        val pageOrders = if (hasNext) fetched.take(limit) else fetched

        val orderIds = pageOrders.mapNotNull { it.id }
        val orderItems = orderItemRepository.findKitchenItemsByOrderIds(orderIds)
        val itemsByOrderId = orderItems.groupBy { it.order.id!! }

        val cards = pageOrders.mapNotNull { o ->
            val oid = o.id!!
            val kitchenItems = itemsByOrderId[oid].orEmpty().map { oi ->
                KitchenOrderItem(
                    orderItemId = oi.id!!,
                    menuId = oi.menu.id!!,
                    menuName = oi.menu.name,
                    quantity = oi.quantity,
                    status = oi.status,
                    requiresCooking = oi.menu.requiresCooking
                )
            }

            if (kitchenItems.isEmpty()) return@mapNotNull null

            KitchenOrderCard(
                orderId = oid,
                tableId = o.table.id!!,
                tableNumber = o.table.tableNumber,
                status = o.status,
                totalAmount = o.totalAmount,
                orderedAt = o.orderedAt,
                items = kitchenItems,
                tableOrderSequence = o.sessionOrderSequence
            )
        }

        val nextCursor =
            if (hasNext && pageOrders.isNotEmpty()) {
                val last = pageOrders.last()
                OrderCursor(
                    orderedAt = last.orderedAt,
                    orderId = last.id!!
                )
            } else null

        return KitchenOrderListResult(
            items = cards,
            nextCursor = nextCursor,
            hasNext = hasNext
        )
    }

    fun getPendingPaymentOrders(storeId: UUID): List<HallPaymentResponse> {
        val timeSlotIds = operationalTimeSlotIds(storeId)
        if (timeSlotIds.isEmpty()) return emptyList()

        val orders = orderRepository.findAllByStoreIdAndTimeSlotIdAndStatuses(
            storeId = storeId,
            timeSlotIds = timeSlotIds,
            statuses = listOf(OrderStatus.PENDING_PAYMENT, OrderStatus.PAYMENT_REQUESTED),
        )
        return orders.map { order ->
            HallPaymentResponse(
                orderId = order.id!!,
                tableId = order.session.table.id!!,
                tableNumber = order.session.table.tableNumber,
                totalAmount = order.totalAmount,
                status = order.status.name
            )
        }
    }

    fun getServingPendingItems(storeId: UUID): List<HallServingResponse> {
        val timeSlotIds = operationalTimeSlotIds(storeId)
        if (timeSlotIds.isEmpty()) return emptyList()

        val items = orderItemRepository.findAllServingPending(
            storeId = storeId,
            timeSlotIds = timeSlotIds,
            orderStatus = OrderStatus.CONFIRMED,
            itemStatuses = listOf(OrderItemStatus.READY, OrderItemStatus.COOKED),
        )
        return items.map { item ->
            HallServingResponse(
                orderId = item.order.id!!,
                orderItemId = item.id!!,
                tableId = item.order.session.table.id!!,
                menuId = item.menu.id!!,
                menuName = item.name,
                quantity = item.quantity,
                tableNumber = item.order.session.table.tableNumber,
                status = item.status.name,
                requiresCooking = item.menu.requiresCooking,
                price = item.price.toInt(),
            )
        }
    }

    fun listHallOrders(
        storeId: UUID,
        status: OrderStatus,
        cursor: OrderCursor?,
        limit: Int
    ): HallOrderListResult {
        val timeSlotIds = operationalTimeSlotIds(storeId)

        val fetched = orderRepository.findHallOrdersPage(
            storeId = storeId,
            status = status,
            timeSlotIds = timeSlotIds,
            cursor = cursor,
            limitPlusOne = limit + 1
        )

        val hasNext = fetched.size > limit
        val pageOrders = if (hasNext) fetched.take(limit) else fetched

        val orderIds = pageOrders.mapNotNull { it.id }
        val orderItems = orderRepository.findItemsByOrderIds(orderIds)
        val itemsByOrderId = orderItems.groupBy { it.order.id!! }

        val cards = pageOrders.map { o ->
            val oid = o.id!!
            HallOrderCard(
                orderId = oid,
                tableId = o.table.id!!,
                tableNumber = o.table.tableNumber,
                status = o.status,
                totalAmount = o.totalAmount,
                orderedAt = o.orderedAt,
                items = itemsByOrderId[oid].orEmpty().map { oi ->
                    HallOrderItem(
                        orderItemId = oi.id!!,
                        name = oi.name,
                        quantity = oi.quantity,
                        status = oi.status,
                        menuId = oi.menu.id!!,
                    )
                },
                tableOrderSequence = o.sessionOrderSequence
            )
        }

        val nextCursor =
            if (hasNext && pageOrders.isNotEmpty()) {
                val last = pageOrders.last()
                OrderCursor(
                    orderedAt = last.orderedAt,
                    orderId = last.id!!
                )
            } else null

        return HallOrderListResult(
            items = cards,
            nextCursor = nextCursor,
            hasNext = hasNext
        )
    }

    /**
     *  POS 호스트 전용
     */

    // POS: active table list
    fun listActiveTables(storeId: UUID): PosTableOrderSummaryListResponse {
        val now = LocalDateTime.now(clock)

        val sessions = tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(storeId)
        val timeSlotId = storeTimeSlotService.findActiveSlotOrNull(storeId)?.id
            ?: sessions.maxByOrNull { session -> session.timeSlot.endTime }?.timeSlot?.id
            ?: throw BusinessException(ErrorCode.ACTIVE_TIME_SLOT_NOT_FOUND)

        val tables = sessions
            .map { it.table }
            .distinctBy { it.id }

        val timeByTableId = sessions.associate { session ->
            session.table.id!! to resolveSessionTime(session, now)
        }

        val sessionIdByTableId = sessions.associate { session ->
            session.table.id!! to session.id
        }

        val sessionIds = sessions.mapNotNull { it.id }
        val orders = if (sessionIds.isEmpty()) emptyList() else orderRepository.findBySessionIds(sessionIds)

        val orderIds = orders.mapNotNull { it.id }

        val executedIssues = if (orderIds.isEmpty()) {
            emptyList()
        } else {
            issueRepository.findAllByStatusAndOrderIds(IssueStatus.EXECUTED, orderIds)
        }

        val executedByOrderId = executedIssues.groupBy { it.orderId }

        return PosOrderAssembler.summaryList(
            storeId = storeId,
            timeSlotId = timeSlotId,
            mode = PosOrderViewMode.ACTIVE,
            tables = tables,
            ordersInSlot = orders,
            executedIssuesByOrderId = executedByOrderId,
            timeByTableId = timeByTableId,
            sessionIdByTableId = sessionIdByTableId
        )
    }


    // POS: history table list
    fun listHistoryTables(storeId: UUID, slotId: UUID): PosTableOrderSummaryListResponse {
        val slot = storeTimeSlotService.getSlot(storeId, slotId)

        val orders = orderRepository.findAllPosOrdersByTimeSlotIdAndSessionStatus(
            storeId = storeId,
            timeSlotId = slot.id!!,
            sessionStatuses = listOf(SessionStatus.CLOSED)
        )

        val orderIds = orders.mapNotNull { it.id }

        val executedIssues = if (orderIds.isEmpty()) emptyList()
        else issueRepository.findAllByStatusAndOrderIds(IssueStatus.EXECUTED, orderIds)

        val executedByOrderId = executedIssues.groupBy { it.orderId }

        val tables = orders
            .map { it.session.table }
            .distinctBy { it.id }

        val sessionIdByTableId = orders
            .groupBy { it.session.table.id!! }
            .mapValues { (_, list) -> list.maxByOrNull { it.orderedAt }?.session?.id }

        val timeByTableId = orders
            .groupBy { it.session.table.id!! }
            .mapNotNull { (tableId, list) ->
                val session = list.maxByOrNull { it.orderedAt }?.session ?: return@mapNotNull null
                tableId to resolveSessionTime(session, LocalDateTime.now(clock))
            }
            .toMap()

        return PosOrderAssembler.summaryList(
            storeId = storeId,
            timeSlotId = slot.id!!,
            mode = PosOrderViewMode.HISTORY,
            tables = tables,
            ordersInSlot = orders,
            executedIssuesByOrderId = executedByOrderId,
            timeByTableId = timeByTableId,
            sessionIdByTableId = sessionIdByTableId
        )
    }
    // POS: active table detail
    fun getActiveTableDetail(
        storeId: UUID,
        tableId: UUID,
    ): PosTableOrderDetailResponse {
        validateTableScope(storeId, tableId)
        val slot = storeTimeSlotService.findActiveSlotOrNull(storeId)
            ?: tableSessionRepository.findActiveSessionBasicByTableId(tableId)?.timeSlot
            ?: throw BusinessException(ErrorCode.ACTIVE_TIME_SLOT_NOT_FOUND)

        return buildTableDetail(
            slot = slot,
            storeId = storeId,
            tableId = tableId,
            sessionStatuses = LIVE_SESSION_STATUSES,
            mode = PosOrderViewMode.ACTIVE
        )
    }

    // POS: historical table detail
    fun getHistorySessionDetail(
        storeId: UUID,
        sessionId: UUID,
        slotId: UUID,
    ): PosTableOrderDetailResponse {
        val session = tableSessionRepository.findById(sessionId)
            .orElseThrow { BusinessException(ErrorCode.SESSION_NOT_FOUND) }

        if (session.table.store.id != storeId) {
            throw BusinessException(ErrorCode.SESSION_NOT_FOUND, "session not in store")
        }

        val slot = storeTimeSlotService.getSlot(storeId, slotId)

        return buildSessionDetail(
            slot = slot,
            storeId = storeId,
            session = session,
            mode = PosOrderViewMode.HISTORY
        )
    }

    private fun buildTableDetail(
        slot: StoreTimeSlot,
        storeId: UUID,
        tableId: UUID,
        sessionStatuses: List<SessionStatus>,
        mode: PosOrderViewMode,
    ): PosTableOrderDetailResponse {
        val table = storeTableRepository.findById(tableId)
            .orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }

        if (table.store.id != storeId) {
            throw BusinessException(ErrorCode.TABLE_NOT_FOUND, "table not in store")
        }

        val orders = orderRepository.findAllPosOrdersByTimeSlotIdAndTableAndSessionStatus(
            storeId = storeId,
            tableId = tableId,
            timeSlotId = slot.id!!,
            sessionStatuses = sessionStatuses
        )

        val orderIds = orders.mapNotNull { it.id }
        val orderItemIds = orders.flatMap { it.orderItems }.mapNotNull { it.id }

        val itemIssues = if (orderItemIds.isEmpty()) emptyList()
        else issueRepository.findAllByOrderItemIds(orderItemIds)

        val latestIssueByItemId = itemIssues
            .filter { it.orderItemId != null }
            .groupBy { it.orderItemId!! }
            .mapValues { (_, list) -> list.maxBy { it.openedAt } }

        val executedIssues = if (orderIds.isEmpty()) emptyList()
        else issueRepository.findAllByStatusAndOrderIds(IssueStatus.EXECUTED, orderIds)

        val targetSession = if (sessionStatuses.any { it in LIVE_SESSION_STATUSES }) {
            tableSessionRepository.findActiveSessionWithParticipantsByTableId(tableId)
        } else {
            null
        }

        val time = targetSession?.let { resolveSessionTime(it, LocalDateTime.now(clock)) }

        return PosOrderAssembler.detail(
            storeId = storeId,
            timeSlotId = slot.id!!,
            sessionId = targetSession?.id,
            mode = mode,
            table = table,
            orders = orders,
            latestIssueByOrderItemId = latestIssueByItemId,
            executedIssuesByOrderId = executedIssues,
            time = time,
        )
    }

    private fun buildSessionDetail(
        slot: StoreTimeSlot,
        storeId: UUID,
        session: TableSession,
        mode: PosOrderViewMode,
    ): PosTableOrderDetailResponse {
        val table = session.table
        val tableId = table.id!!

        val orders = orderRepository.findAllPosOrdersByTimeSlotIdAndTableAndSessionStatus(
            storeId = storeId,
            tableId = tableId,
            timeSlotId = slot.id!!,
            sessionStatuses = listOf(SessionStatus.CLOSED)
        ).filter { it.session.id == session.id }

        val orderIds = orders.mapNotNull { it.id }
        val orderItemIds = orders.flatMap { it.orderItems }.mapNotNull { it.id }

        val itemIssues = if (orderItemIds.isEmpty()) emptyList()
        else issueRepository.findAllByOrderItemIds(orderItemIds)

        val latestIssueByItemId = itemIssues
            .filter { it.orderItemId != null }
            .groupBy { it.orderItemId!! }
            .mapValues { (_, list) -> list.maxBy { it.openedAt } }

        val executedIssues = if (orderIds.isEmpty()) emptyList()
        else issueRepository.findAllByStatusAndOrderIds(IssueStatus.EXECUTED, orderIds)

        return PosOrderAssembler.detail(
            storeId = storeId,
            timeSlotId = slot.id!!,
            sessionId = session.id,
            mode = mode,
            table = table,
            orders = orders,
            latestIssueByOrderItemId = latestIssueByItemId,
            executedIssuesByOrderId = executedIssues,
            time = resolveSessionTime(session, LocalDateTime.now(clock)),
        )
    }

    private fun resolveSessionTime(
        session: TableSession,
        now: LocalDateTime
    ): PosSessionTime {
        val participantPasses = session.participants.map { it.pass }

        if (participantPasses.isNotEmpty()) {
            val enteredAt = participantPasses.mapNotNull { it.activatedAt }.minOrNull()
            val expiresAt = participantPasses.mapNotNull { it.expiresAt }.maxOrNull()
            val remainingMinutes = expiresAt
                ?.let { Duration.between(now, it).toMinutes().coerceAtLeast(0) }

            val timeOver = participantPasses.none { it.isOrderable(now) }

            return PosSessionTime(
                enteredAt = enteredAt,
                expiresAt = expiresAt,
                remainingMinutes = remainingMinutes,
                timeOver = timeOver,
            )
        }

        val enteredAt = session.startedAt
        val expiresAt = enteredAt?.plusMinutes(session.table.store.timeLimit.toLong())
        val remainingMinutes = expiresAt
            ?.let { Duration.between(now, it).toMinutes().coerceAtLeast(0) }

        val timeOver = expiresAt?.let { !it.isAfter(now) } ?: false

        return PosSessionTime(
            enteredAt = enteredAt,
            expiresAt = expiresAt,
            remainingMinutes = remainingMinutes,
            timeOver = timeOver,
        )
    }

    /*
    * hall Table Order 페이지용
    * */
    // hall
    fun findRoundsByTable(
        storeId: UUID,
        tableId: UUID
    ): List<OrderRoundResponse> {
        validateTableScope(storeId, tableId)
        val currentSession = tableSessionRepository.findActiveSessionBasicByTableId(tableId) ?: return emptyList()
        val slot = currentSession.timeSlot
        val orders = orderRepository.findWithItemsBySessionIdAndTimeSlotId(currentSession.id!!, slot.id!!)
        return orders.map({ order ->
            OrderRoundResponse(
                orderId = order.id!!,
                sequence = order.sessionOrderSequence,
                orderedAt = order.orderedAt,
                status = order.status,
                items = order.orderItems.map { item ->
                    OrderItemInRoundResponse(
                        orderItemId = item.id!!,
                        menuId = item.menu.id!!,
                        name = item.name,
                        quantity = item.quantity,
                        price = item.price,
                        status = item.status,
                    )
                }
            )
        })
    }


    private fun validateTableScope(storeId: UUID, tableId: UUID) =
        storeTableRepository.findById(tableId)
            .orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }
            .also { table ->
                if (table.store.id != storeId) {
                    throw BusinessException(ErrorCode.TABLE_NOT_FOUND, "table not in store")
                }
            }

}
