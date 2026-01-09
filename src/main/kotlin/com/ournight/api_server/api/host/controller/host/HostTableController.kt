package com.ournight.api_server.api.host.controller.host

import com.ournight.api_server.api.host.dto.StoreTableCreateRequest
import com.ournight.api_server.api.host.dto.StoreTableResponse
import com.ournight.api_server.api.host.dto.StoreTableUpdateRequest
import com.ournight.api_server.domain.store.application.StoreTableService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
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

    @PutMapping("/{tableId}")
    fun updateStoreTable(
        @PathVariable tableId: UUID,
        @RequestBody request: StoreTableUpdateRequest
    ): ResponseEntity<StoreTableResponse> {
        val table = storeTableService.updateStoreTable(tableId, request) ?: return ResponseEntity.notFound().build()

        return ResponseEntity.ok(
            StoreTableResponse(table.id!!, table.tableNumber, table.capacity, table.qrLink)
        )
    }

    @GetMapping
    fun getStoreTables(
        @PathVariable storeId: UUID
    ): ResponseEntity<List<StoreTableResponse>> {
        val response = storeTableService.getStoreTablesByStoreId(storeId)
        return ResponseEntity.ok(response)
    }

    @DeleteMapping("/{tableId}")
    fun deleteStoreTable(
        @PathVariable storeId: UUID,
        @PathVariable tableId: UUID
    ): ResponseEntity<Void> {
        val deleted = storeTableService.deleteStoreTable(tableId)
        return if (deleted) ResponseEntity.ok().build() else ResponseEntity.notFound().build()
    }
}