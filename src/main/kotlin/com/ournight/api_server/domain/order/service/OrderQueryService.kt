package com.ournight.api_server.domain.order.service

import com.ournight.api_server.api.pos.dto.HallPaymentResponse
import com.ournight.api_server.api.pos.dto.HallServingResponse
import com.ournight.api_server.domain.order.model.IssueCaseStatus
import com.ournight.api_server.domain.order.model.OrderCursor
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.IssueCaseRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.order.view.HallOrderCard
import com.ournight.api_server.domain.order.view.HallOrderItem
import com.ournight.api_server.domain.order.view.HallOrderListResult
import com.ournight.api_server.domain.order.view.KitchenOrderCard
import com.ournight.api_server.domain.order.view.KitchenOrderItem
import com.ournight.api_server.domain.order.view.KitchenOrderListResult
import com.ournight.api_server.domain.order.view.PosOrderViewAssembler
import com.ournight.api_server.domain.order.view.PosOrderViewModeView
import com.ournight.api_server.domain.order.view.PosTableOrderDetailView
import com.ournight.api_server.domain.order.view.PosTableOrderSummaryListView
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class OrderQueryService(
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,

    private val storeTimeSlotRepository: StoreTimeSlotRepository,
    private val storeTableRepository: StoreTableRepository,
    private val issueCaseRepository: IssueCaseRepository,
) {

    fun listKitchenOrders(
        storeId: UUID,
        cursor: OrderCursor?,
        limit: Int,
    ): KitchenOrderListResult {

        val fetched = orderRepository.findKitchenOrdersPage(
            storeId = storeId,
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
            KitchenOrderCard(
                orderId = oid,
                tableNo = o.storeTable.tableNumber,
                status = o.status,
                totalAmount = o.totalAmount,
                orderedAt = o.orderedAt,
                items = itemsByOrderId[oid].orEmpty().map { oi ->
                    KitchenOrderItem(
                        orderItemId = oi.id!!,
                        name = oi.name,
                        quantity = oi.quantity,
                        status = oi.status
                    )
                },
                tableOrderSequence = o.tableOrderSequence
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
        val orders = orderRepository.findAllByStoreIdAndStatus(storeId, OrderStatus.PAYMENT_REQUESTED)
        return orders.map { order ->
            HallPaymentResponse(
                orderId = order.id!!,
                tableNumber = order.storeTable.tableNumber,
                totalAmount = order.totalAmount,
                status = order.status.name
            )
        }
    }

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

    fun listHallOrders(
        storeId: UUID,
        status: OrderStatus,
        cursor: OrderCursor?,
        limit: Int
    ): HallOrderListResult {

        val fetched = orderRepository.findHallOrdersPage(
            storeId = storeId,
            status = status,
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
                tableNo = o.storeTable.tableNumber,
                status = o.status,
                totalAmount = o.totalAmount,
                orderedAt = o.orderedAt,
                items = itemsByOrderId[oid].orEmpty().map { oi ->
                    HallOrderItem(
                        orderItemId = oi.id!!,
                        name = oi.name,
                        quantity = oi.quantity,
                        status = oi.status
                    )
                },
                tableOrderSequence = o.tableOrderSequence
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
    fun listActiveTables(storeId: UUID, timeSlotId: UUID): PosTableOrderSummaryListView {
        val slot = storeTimeSlotRepository.findById(timeSlotId)
            .orElseThrow { BusinessException(ErrorCode.TIMESLOT_INVALID, "timeSlot not found") }

        val tables = storeTableRepository.findAllByStoreIdAndStatus(storeId, StoreTableStatus.OCCUPIED)

        val orders = orderRepository.findAllPosOrdersInRange(storeId, slot.startTime, slot.endTime)
        val orderIds = orders.mapNotNull { it.id }

        val resolvedIssues = if (orderIds.isEmpty()) emptyList()
        else issueCaseRepository.findAllByStatusAndOrderIds(IssueCaseStatus.RESOLVED, orderIds)

        val resolvedByOrderId = resolvedIssues.groupBy { it.orderId }

        // slot 내 주문 중, active table에 속한 것만 반영
        val activeTableIds = tables.map { it.id!! }.toHashSet()
        val ordersFiltered = orders.filter { activeTableIds.contains(it.storeTable.id!!) }

        return PosOrderViewAssembler.summaryList(
            storeId = storeId,
            timeSlotId = timeSlotId,
            mode = PosOrderViewModeView.ACTIVE,
            tables = tables,
            ordersInSlot = ordersFiltered,
            resolvedIssuesByOrderId = resolvedByOrderId
        )
    }

    // POS: history table list
    fun listHistoryTables(storeId: UUID, timeSlotId: UUID): PosTableOrderSummaryListView {
        val slot = storeTimeSlotRepository.findById(timeSlotId)
            .orElseThrow { BusinessException(ErrorCode.TIMESLOT_INVALID, "timeSlot not found") }

        val tables = storeTableRepository.findAllByStoreIdAndStatus(storeId, StoreTableStatus.VACANT)

        val orders = orderRepository.findAllPosOrdersInRange(storeId, slot.startTime, slot.endTime)
        val orderIds = orders.mapNotNull { it.id }

        val resolvedIssues = if (orderIds.isEmpty()) emptyList()
        else issueCaseRepository.findAllByStatusAndOrderIds(IssueCaseStatus.RESOLVED, orderIds)

        val resolvedByOrderId = resolvedIssues.groupBy { it.orderId }

        val historyTableIds = tables.map { it.id!! }.toHashSet()
        val ordersFiltered = orders.filter { historyTableIds.contains(it.storeTable.id!!) }

        return PosOrderViewAssembler.summaryList(
            storeId = storeId,
            timeSlotId = timeSlotId,
            mode = PosOrderViewModeView.HISTORY,
            tables = tables,
            ordersInSlot = ordersFiltered,
            resolvedIssuesByOrderId = resolvedByOrderId
        )
    }

    // POS: active table detail
    fun getActiveTableDetail(
        storeId: UUID,
        timeSlotId: UUID,
        tableId: UUID,
    ): PosTableOrderDetailView {
        val table = validateTableScopeAndStatus(
            storeId = storeId,
            tableId = tableId,
            expectedStatus = StoreTableStatus.OCCUPIED,
            notMatchedMessage = "active table이 아닙니다."
        )
        return buildTableDetail(storeId, timeSlotId, table.id!!)
    }
    // POS: historical table detail
    fun getHistoryTableDetail(
        storeId: UUID,
        timeSlotId: UUID,
        tableId: UUID,
    ): PosTableOrderDetailView {
        val table = validateTableScopeAndStatus(
            storeId = storeId,
            tableId = tableId,
            expectedStatus = StoreTableStatus.VACANT,
            notMatchedMessage = "history table이 아닙니다."
        )
        return buildTableDetail(storeId, timeSlotId, table.id!!)
    }

    private fun buildTableDetail(
        storeId: UUID,
        timeSlotId: UUID,
        tableId: UUID,
    ): PosTableOrderDetailView {
        val slot = storeTimeSlotRepository.findById(timeSlotId)
            .orElseThrow { BusinessException(ErrorCode.TIMESLOT_INVALID, "timeSlot not found") }

        val table = storeTableRepository.findById(tableId)
            .orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }

        if (table.store.id != storeId) {
            throw BusinessException(ErrorCode.TABLE_NOT_FOUND, "table not in store")
        }

        val orders = orderRepository.findAllPosOrdersInRangeByTable(
            storeId = storeId,
            tableId = tableId,
            from = slot.startTime,
            to = slot.endTime
        )

        val orderIds = orders.mapNotNull { it.id }
        val orderItemIds = orders.flatMap { it.orderItems }.mapNotNull { it.id }

        val itemIssues = if (orderItemIds.isEmpty()) {
            emptyList()
        } else {
            issueCaseRepository.findAllByOrderItemIds(orderItemIds)
        }

        val latestIssueByItemId = itemIssues
            .filter { it.orderItemId != null }
            .groupBy { it.orderItemId!! }
            .mapValues { (_, list) -> list.maxBy { it.createdAt } }

        val resolvedIssues = if (orderIds.isEmpty()) {
            emptyList()
        } else {
            issueCaseRepository.findAllByStatusAndOrderIds(IssueCaseStatus.RESOLVED, orderIds)
        }

        return PosOrderViewAssembler.detail(
            storeId = storeId,
            timeSlotId = timeSlotId,
            table = table,
            orders = orders,
            latestIssueByOrderItemId = latestIssueByItemId,
            resolvedIssuesByOrderId = resolvedIssues
        )
    }

    private fun validateTableScopeAndStatus(
        storeId: UUID,
        tableId: UUID,
        expectedStatus: StoreTableStatus,
        notMatchedMessage: String,
    ) = storeTableRepository.findById(tableId)
        .orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }
        .also { table ->
            if (table.store.id != storeId) {
                throw BusinessException(ErrorCode.TABLE_NOT_FOUND, "table not in store")
            }
            if (table.status != expectedStatus) {
                throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, notMatchedMessage)
            }
        }



}