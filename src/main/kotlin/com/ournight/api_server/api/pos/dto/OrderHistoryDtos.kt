package com.ournight.api_server.api.pos.dto

import com.ournight.api_server.domain.order.model.IssueCaseStatus
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.store.model.StoreTableStatus
import java.time.LocalDateTime
import java.util.UUID

data class PosTableOrderSummaryListResponse(
    val storeId: UUID,
    val timeSlotId: UUID,
    val mode: PosOrderViewMode,
    val tables: List<PosTableOrderSummary>,
)

enum class PosOrderViewMode {
    ACTIVE,
    HISTORY,
}

data class PosTableOrderSummary(
    val tableId: UUID,
    val tableNumber: Int,
    val tableStatus: StoreTableStatus,
    val lastEventAt: LocalDateTime,
    val paidAmount: Long,
    val itemCount: Int,
    val itemPreview: String,
)

data class PosTableOrderDetailResponse(
    val storeId: UUID,
    val timeSlotId: UUID,
    val table: PosTableHeader,
    val summary: PosPaymentSummary,
    val orderGroups: List<PosOrderGroup>,
)

data class PosTableHeader(
    val tableId: UUID,
    val tableNumber: Int,
    val tableStatus: StoreTableStatus,
    val enteredAt: LocalDateTime?,
)

data class PosPaymentSummary(
    val paidAmount: Long,
    val orderAmount: Long,
    val refundAmount: Long,
)

/**
 * group = Order.tableOrderSequence 단위 묶음
 */
data class PosOrderGroup(
    val groupNo: Int,                 // Order.tableOrderSequence
    val orderedAt: LocalDateTime,     // Order.orderedAt
    val orderId: UUID,
    val status: OrderStatus,
    val lines: List<PosOrderLine>,
)

/**
 * line = OrderItem
 */
data class PosOrderLine(
    val lineId: UUID,                 // OrderItem.id
    val menuId: UUID,                 // StoreMenu.id
    val menuName: String,             // OrderItem.name
    val qty: Int,                     // OrderItem.quantity (cancel 시 0일 수도 있음)
    val unitPrice: Long,              // OrderItem.price
    val linePrice: Long,              // unitPrice * qty (서버 확정)
    val itemStatus: OrderItemStatus,
    val issue: PosIssueSummary? = null,
)

data class PosIssueSummary(
    val issueCaseId: UUID,
    val status: IssueCaseStatus,  // OPEN/RESOLVED/VOID
    val amount: Long,
    val createdAt: LocalDateTime,
    val resolvedAt: LocalDateTime?,
)