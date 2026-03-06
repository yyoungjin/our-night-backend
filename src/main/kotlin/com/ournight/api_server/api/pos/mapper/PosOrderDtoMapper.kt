package com.ournight.api_server.api.pos.mapper


import com.ournight.api_server.api.pos.dto.*
import com.ournight.api_server.domain.order.view.*

object PosDtoMapper {

    fun toDto(view: PosTableOrderSummaryListView): PosTableOrderSummaryListResponse =
        PosTableOrderSummaryListResponse(
            storeId = view.storeId,
            timeSlotId = view.timeSlotId,
            mode = when (view.mode) {
                PosOrderViewModeView.ACTIVE -> PosOrderViewMode.ACTIVE
                PosOrderViewModeView.HISTORY -> PosOrderViewMode.HISTORY
            },
            tables = view.tables.map { t ->
                PosTableOrderSummary(
                    tableId = t.tableId,
                    tableNumber = t.tableNumber,
                    tableStatus = t.tableStatus,
                    lastEventAt = t.lastEventAt,
                    paidAmount = t.paidAmount,
                    itemCount = t.itemCount,
                    itemPreview = t.itemPreview
                )
            }
        )

    fun toDto(view: PosTableOrderDetailView): PosTableOrderDetailResponse =
        PosTableOrderDetailResponse(
            storeId = view.storeId,
            timeSlotId = view.timeSlotId,
            table = PosTableHeader(
                tableId = view.table.tableId,
                tableNumber = view.table.tableNumber,
                tableStatus = view.table.tableStatus,
                enteredAt = view.table.enteredAt
            ),
            summary = PosPaymentSummary(
                paidAmount = view.summary.paidAmount,
                orderAmount = view.summary.orderAmount,
                refundAmount = view.summary.refundAmount
            ),
            orderGroups = view.orderGroups.map { g ->
                PosOrderGroup(
                    groupNo = g.groupNo,
                    orderedAt = g.orderedAt,
                    orderId = g.orderId,
                    status = g.status,
                    lines = g.lines.map { l ->
                        PosOrderLine(
                            lineId = l.lineId,
                            menuId = l.menuId,
                            menuName = l.menuName,
                            qty = l.qty,
                            unitPrice = l.unitPrice,
                            linePrice = l.linePrice,
                            itemStatus = l.itemStatus,
                            issue = l.issue?.let { isv ->
                                PosIssueSummary(
                                    issueCaseId = isv.issueCaseId,
                                    status = isv.status,
                                    amount = isv.amount,
                                    createdAt = isv.createdAt,
                                    resolvedAt = isv.resolvedAt
                                )
                            }
                        )
                    }
                )
            }
        )
}