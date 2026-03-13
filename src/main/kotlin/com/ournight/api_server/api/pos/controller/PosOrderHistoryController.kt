package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.pos.dto.PosTableOrderDetailResponse
import com.ournight.api_server.api.pos.dto.PosTableOrderSummaryListResponse
import com.ournight.api_server.api.pos.mapper.PosDtoMapper
import com.ournight.api_server.domain.order.service.OrderQueryService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID


@RestController
@RequestMapping("/api/pos/{storeId}/time-slots/{timeSlotId}/orders")
class PosOrderHistoryController(
    private val posOrderQueryService: OrderQueryService
) {

    @GetMapping("/active")
    fun listActiveOrders(
        @PathVariable("storeId") storeId: UUID,
        @PathVariable("timeSlotId") timeSlotId: UUID,
    ): PosTableOrderSummaryListResponse {
        val view = posOrderQueryService.listActiveTables(storeId, timeSlotId)
        return PosDtoMapper.toDto(view)
    }

    @GetMapping("/active/{tableId}")
    fun getActiveOrdersByTable(
        @PathVariable("storeId") storeId: UUID,
        @PathVariable("timeSlotId") timeSlotId: UUID,
        @PathVariable("tableId") tableId: UUID,
    ) : PosTableOrderDetailResponse {
        val view = posOrderQueryService.getActiveTableDetail(storeId, timeSlotId, tableId)
        return PosDtoMapper.toDto(view)
    }


    @GetMapping("/history")
    fun listOrderHistory(
        @PathVariable("storeId") storeId: UUID,
        @PathVariable("timeSlotId") timeSlotId: UUID,
    ): PosTableOrderSummaryListResponse {
        val view = posOrderQueryService.listHistoryTables(storeId, timeSlotId)
        return PosDtoMapper.toDto(view)
    }

    @GetMapping("/history/{tableId}")
    fun getOrderHistoryByTable(
        @PathVariable("storeId") storeId: UUID,
        @PathVariable("timeSlotId") timeSlotId: UUID,
        @PathVariable("tableId") tableId: UUID,
    ): PosTableOrderDetailResponse {
        val view = posOrderQueryService.getHistoryTableDetail(storeId, timeSlotId, tableId)
        return PosDtoMapper.toDto(view)
    }
}