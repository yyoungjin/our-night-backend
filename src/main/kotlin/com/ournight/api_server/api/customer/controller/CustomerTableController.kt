package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.host.dto.StoreTableDetailResponse
import com.ournight.api_server.domain.store.application.StoreTableService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/client/tables")
class CustomerTableController(
    private val storeTableService: StoreTableService
) {
    @GetMapping("/{tableId}")
    fun getTableDetail(@PathVariable tableId: UUID): ResponseEntity<StoreTableDetailResponse> {
        val response = storeTableService.getStoreTableDetail(tableId)
        return ResponseEntity.ok(response)
    }
}