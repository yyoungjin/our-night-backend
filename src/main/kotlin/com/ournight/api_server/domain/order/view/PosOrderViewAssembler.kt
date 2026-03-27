package com.ournight.api_server.domain.order.view

import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.model.IssueCase
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.store.domain.StoreTable
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

object PosOrderViewAssembler {

    fun summaryList(
        storeId: UUID,
        timeSlotId: UUID,
        mode: PosOrderViewModeView,
        tables: List<StoreTable>,
        ordersInSlot: List<Order>,
        resolvedIssuesByOrderId: Map<UUID, List<IssueCase>>,
        timeByTableId: Map<UUID, PosSessionTimeView>,
    ): PosTableOrderSummaryListView {

        val ordersByTableId = ordersInSlot.groupBy { it.table.id!! }

        val tableViews = tables.map { t ->
            val tableOrders = ordersByTableId[t.id!!].orEmpty()
            val time = timeByTableId[t.id!!]

            val lastEventAt = tableOrders
                .flatMap { listOf(it.orderedAt, it.completedAt) }
                .filterNotNull()
                .maxOrNull() ?: LocalDateTime.MIN

            val orderAmount = sumNonCanceledItemsAmount(tableOrders)

            val refundAmount = tableOrders
                .mapNotNull { it.id }
                .flatMap { orderId -> resolvedIssuesByOrderId[orderId].orEmpty() }
                .sumAmount()

            val paidAmount = (orderAmount - refundAmount).coerceAtLeast(0L)

            val (itemCount, preview) = buildPreview(tableOrders)

            PosTableOrderSummaryView(
                tableId = t.id!!,
                tableNumber = t.tableNumber,
                tableStatus = t.status,
                lastEventAt = lastEventAt,
                paidAmount = paidAmount,
                itemCount = itemCount,
                itemPreview = preview,
                enteredAt = time?.enteredAt,
                expiresAt = time?.expiresAt,
                remainingMinutes = time?.remainingMinutes,
                timeOver = time?.timeOver ?: false,
                timeBasis = time?.basis
            )
        }.sortedByDescending { it.lastEventAt }

        return PosTableOrderSummaryListView(
            storeId = storeId,
            timeSlotId = timeSlotId,
            mode = mode,
            tables = tableViews
        )
    }

    fun summaryListFromRows(
        storeId: UUID,
        timeSlotId: UUID,
        mode: PosOrderViewModeView,
        tables: List<StoreTable>,
        orderRows: List<ActiveTableOrderRow>,
        resolvedIssuesByOrderId: Map<UUID, List<IssueCase>>,
        timeByTableId: Map<UUID, PosSessionTimeView>,
    ): PosTableOrderSummaryListView {

        val rowsByTableId = orderRows.groupBy { it.tableId }

        val tableViews = tables.map { t ->
            val tableRows = rowsByTableId[t.id!!].orEmpty()
            val time = timeByTableId[t.id!!]

            val lastEventAt = tableRows
                .map { it.orderedAt }
                .maxOrNull() ?: LocalDateTime.MIN

            val orderAmount = tableRows.sumOf { it.totalAmount.toLongSafe() }

            val refundAmount = tableRows
                .flatMap { row -> resolvedIssuesByOrderId[row.orderId].orEmpty() }
                .sumAmount()

            val paidAmount = (orderAmount - refundAmount).coerceAtLeast(0L)

            val itemCount = tableRows.size
            val preview = buildPreviewFromRows(tableRows)

            PosTableOrderSummaryView(
                tableId = t.id!!,
                tableNumber = t.tableNumber,
                tableStatus = t.status,
                lastEventAt = lastEventAt,
                paidAmount = paidAmount,
                itemCount = itemCount,
                itemPreview = preview,
                enteredAt = time?.enteredAt,
                expiresAt = time?.expiresAt,
                remainingMinutes = time?.remainingMinutes,
                timeOver = time?.timeOver ?: false,
                timeBasis = time?.basis
            )
        }.sortedByDescending { it.lastEventAt }

        return PosTableOrderSummaryListView(
            storeId = storeId,
            timeSlotId = timeSlotId,
            mode = mode,
            tables = tableViews
        )
    }

    fun detail(
        storeId: UUID,
        timeSlotId: UUID,
        table: StoreTable,
        orders: List<Order>,
        latestIssueByOrderItemId: Map<UUID, IssueCase>,
        resolvedIssuesByOrderId: List<IssueCase>,
        time: PosSessionTimeView?,
    ): PosTableOrderDetailView {

        val orderAmount = sumNonCanceledItemsAmount(orders)
        val refundAmount = resolvedIssuesByOrderId.sumAmount()
        val paidAmount = (orderAmount - refundAmount).coerceAtLeast(0L)

        val groups = orders.map { o ->
            PosOrderGroupView(
                groupNo = o.sessionOrderSequence,
                orderedAt = o.orderedAt,
                orderId = o.id!!,
                status = o.status,
                lines = o.orderItems
                    .sortedBy { it.id.toString() }
                    .map { oi ->
                        val unit = oi.price.toLongSafe()
                        val qty = oi.quantity
                        val linePrice = unit * qty.toLong()
                        val issue = latestIssueByOrderItemId[oi.id!!]

                        PosOrderLineView(
                            lineId = oi.id!!,
                            menuId = oi.menu.id!!,
                            menuName = oi.name,
                            qty = qty,
                            unitPrice = unit,
                            linePrice = linePrice,
                            itemStatus = oi.status,
                            issue = issue?.toIssueView()
                        )
                    }
            )
        }

        return PosTableOrderDetailView(
            storeId = storeId,
            timeSlotId = timeSlotId,
            table = PosTableHeaderView(
                tableId = table.id!!,
                tableNumber = table.tableNumber,
                tableStatus = table.status,
                enteredAt = time?.enteredAt,
                expiresAt = time?.expiresAt,
                remainingMinutes = time?.remainingMinutes,
                timeOver = time?.timeOver ?: false,
                timeBasis = time?.basis
            ),
            summary = PosPaymentSummaryView(
                paidAmount = paidAmount,
                orderAmount = orderAmount,
                refundAmount = refundAmount
            ),
            orderGroups = groups
        )
    }

    private fun IssueCase.toIssueView(): PosIssueSummaryView =
        PosIssueSummaryView(
            issueCaseId = this.id!!,
            status = this.status,
            amount = this.amount.toLongSafe(),
            createdAt = this.createdAt,
            resolvedAt = this.resolvedAt
        )

    private fun sumNonCanceledItemsAmount(orders: List<Order>): Long {
        var acc = 0L
        for (o in orders) {
            for (it in o.orderItems) {
                if (it.status == OrderItemStatus.CANCELED) continue
                if (it.quantity <= 0) continue
                acc += it.price.toLongSafe() * it.quantity.toLong()
            }
        }
        return acc
    }

    private fun buildPreview(orders: List<Order>): Pair<Int, String> {
        val names = mutableListOf<String>()
        var count = 0

        for (o in orders) {
            for (it in o.orderItems) {
                if (it.status == OrderItemStatus.CANCELED) continue
                if (it.quantity <= 0) continue
                count += it.quantity
                names.add(it.name)
            }
        }
        if (count == 0) return 0 to ""

        val first = names.firstOrNull().orEmpty()
        val second = names.drop(1).firstOrNull()
        val preview = if (second == null) {
            "$first + $count"
        } else {
            "$first+$second + $count"
        }
        return count to preview
    }

    private fun buildPreviewFromRows(rows: List<ActiveTableOrderRow>): String {
        if (rows.isEmpty()) return ""

        val firstSeq = rows.minByOrNull { it.sessionOrderSequence }?.sessionOrderSequence
        val lastSeq = rows.maxByOrNull { it.sessionOrderSequence }?.sessionOrderSequence

        return when {
            firstSeq == null || lastSeq == null -> ""
            firstSeq == lastSeq -> "order $firstSeq"
            else -> "order $firstSeq-$lastSeq"
        }
    }

    private fun List<IssueCase>.sumAmount(): Long =
        this.fold(0L) { acc, ic -> acc + ic.amount.toLongSafe() }

    private fun BigDecimal.toLongSafe(): Long = this.toLong()
}