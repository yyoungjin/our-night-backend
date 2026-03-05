package com.ournight.api_server.api.host.controller

import com.ournight.api_server.api.host.dto.HostStoreTableResponse
import com.ournight.api_server.api.host.dto.StoreTableCreateRequest
import com.ournight.api_server.api.host.dto.StoreTableUpdateRequest
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/host/stores/{storeId}/tables")
class HostTableController(
    private val storeTableService: StoreTableService
) {
    @PostMapping
    fun createStoreTable(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @RequestBody request: StoreTableCreateRequest
    ): ResponseEntity<HostStoreTableResponse> {
        val table = storeTableService.createStoreTable(request) ?: return ResponseEntity.notFound().build()

        return ResponseEntity.status(HttpStatus.CREATED).body(
            HostStoreTableResponse(table.id!!, table.tableNumber, table.capacity, table.status.name, table.qrLink)
        )
    }

    @PutMapping("/{tableId}")
    fun updateStoreTable(
        @LoginUser user: User,
        @PathVariable tableId: UUID,
        @RequestBody request: StoreTableUpdateRequest
    ): ResponseEntity<HostStoreTableResponse> {
        val table = storeTableService.updateStoreTable(tableId, request) ?: return ResponseEntity.notFound().build()

        return ResponseEntity.ok(
            HostStoreTableResponse(table.id!!, table.tableNumber, table.capacity, table.status.name, table.qrLink)
        )
    }

    @GetMapping
    fun getStoreTables(
        @LoginUser user: User,
        @PathVariable storeId: UUID
    ): ResponseEntity<List<HostStoreTableResponse>> {
        val response = storeTableService.getStoreTablesByStoreId(storeId)
        return ResponseEntity.ok(response)
    }

    @DeleteMapping("/{tableId}")
    fun deleteStoreTable(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable tableId: UUID
    ): ResponseEntity<Void> {
        val deleted = storeTableService.deleteStoreTable(tableId)
        return if (deleted) ResponseEntity.ok().build() else ResponseEntity.notFound().build()
    }
}