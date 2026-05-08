package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.pos.dto.PosTableOrderDetailResponse
import com.ournight.api_server.api.pos.dto.PosTableOrderSummaryListResponse
import com.ournight.api_server.domain.order.service.OrderQueryService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/orders")
class PosOrderHistoryController(
    private val posOrderQueryService: OrderQueryService
) {

    @GetMapping("/active")
    fun listActiveOrders(
        @PathVariable storeId: UUID,
    ): PosTableOrderSummaryListResponse =
        posOrderQueryService.listActiveTables(storeId)

    @GetMapping("/active/{tableId}")
    fun getActiveOrderByTable(
        @PathVariable storeId: UUID,
        @PathVariable tableId: UUID,
    ): PosTableOrderDetailResponse =
        posOrderQueryService.getActiveTableDetail(storeId, tableId)

    @GetMapping("/history")
    fun listOrderHistory(
        @PathVariable storeId: UUID,
        @RequestParam slotId: UUID,
    ): PosTableOrderSummaryListResponse =
        posOrderQueryService.listHistoryTables(storeId, slotId)

    @GetMapping("/history/{sessionId}")
    fun getOrderHistoryBySession(
        @PathVariable storeId: UUID,
        @PathVariable sessionId: UUID,
        @RequestParam slotId: UUID,
    ): PosTableOrderDetailResponse =
        posOrderQueryService.getHistorySessionDetail(storeId, sessionId, slotId)
}
