package com.ournight.api_server.api.host.controller

import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.api.host.dto.StoreTableCreateRequest
import com.ournight.api_server.api.host.dto.StoreTableDetailResponse
import com.ournight.api_server.api.host.dto.StoreTableResponse
import com.ournight.api_server.api.host.dto.StoreTableUpdateRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/host/stores/{storeId}/tables")
class HostTableController(
    private val storeTableService: StoreTableService
) {
    @PostMapping
    fun createStoreTable(@RequestBody request: StoreTableCreateRequest): ResponseEntity<StoreTableResponse> {
        val table = storeTableService.createStoreTable(request) ?: return ResponseEntity.notFound().build()

        return ResponseEntity.status(HttpStatus.CREATED).body(
            StoreTableResponse(table.id!!, table.tableNumber, table.capacity, table.qrLink)
        )
    }

    @PutMapping("/{id}")
    fun updateStoreTable(
        @PathVariable id: UUID,
        @RequestBody request: StoreTableUpdateRequest
    ): ResponseEntity<StoreTableResponse> {
        val table = storeTableService.updateStoreTable(id, request) ?: return ResponseEntity.notFound().build()

        return ResponseEntity.ok(
            StoreTableResponse(table.id!!, table.tableNumber, table.capacity, table.qrLink)
        )
    }

    @GetMapping
    fun getStoreTablesByStoreId(@RequestParam storeId: UUID): ResponseEntity<List<StoreTableResponse>> {
        val storeTables = storeTableService.getStoreTablesByStoreId(storeId)
        val response = storeTables.map { table ->
            StoreTableResponse(
                id = table.id!!,
                tableNumber = table.tableNumber,
                capacity = table.capacity,
                qrLink = table.qrLink
            )
        }
        return ResponseEntity.ok(response)
    }

    // 단건 조회 (Store 정보와 Menu 리스트 포함)
//    @GetMapping("/{id}")
//    fun getStoreTableById(@PathVariable id: UUID): ResponseEntity<StoreTableDetailResponse> {
//
//    }
}