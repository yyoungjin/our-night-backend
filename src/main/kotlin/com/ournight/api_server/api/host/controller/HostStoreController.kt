package com.ournight.api_server.api.host.controller

import com.ournight.api_server.domain.store.application.StoreService
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.api.host.dto.StoreCreateRequest
import com.ournight.api_server.api.host.dto.StoreResponse
import com.ournight.api_server.api.host.dto.StoreUpdateRequest
import com.ournight.api_server.domain.user.model.User
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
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
@RequestMapping("/api/host/stores")
class HostStoreController(
    private val storeService: StoreService
) {
    @PostMapping
    fun createStore(
        @AuthenticationPrincipal user: User,
        @RequestBody request: StoreCreateRequest
    ): ResponseEntity<StoreResponse> {
        val store = storeService.createStore(user, request)
        val response = StoreResponse(store.id!!, store.venue.id!!, store.name, store.type.value, store.isActive)
        return ResponseEntity.status(HttpStatus.CREATED).body(response)
    }

    @PutMapping("/{storeId}")
    fun updateStore(
        @PathVariable storeId: UUID,
        @RequestBody request: StoreUpdateRequest
    ): ResponseEntity<StoreResponse> {
        val store = storeService.updateStore(storeId, request) ?: return ResponseEntity.notFound().build()
        val response = StoreResponse(store.id!!, store.venue.id!!, store.name, store.type.value, store.isActive)
        return ResponseEntity.ok(response)
    }

    // 삭제
    @DeleteMapping("/{id}")
    fun deleteStore(@PathVariable id: UUID): ResponseEntity<Void> {
        return if (storeService.deleteStore(id)) {
            ResponseEntity.noContent().build()
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping
    fun getAllStores(): ResponseEntity<List<StoreResponse>> {
        val stores = storeService.getAllStores()
        val response = stores.map { store ->
            StoreResponse(
                id = store.id!!,
                venueId = store.venue.id!!,
                name = store.name,
                type = store.type.value,
                isActive = store.isActive
            )
        }
        return ResponseEntity.ok(response)
    }

    @GetMapping("/{id}")
    fun getStoreById(@PathVariable id: UUID): ResponseEntity<StoreResponse> {
        val store = storeService.getStoreById(id)
            ?: return ResponseEntity.notFound().build()

        return ResponseEntity.ok(
            StoreResponse(
                id = store.id!!,
                venueId = store.venue.id!!,
                name = store.name,
                type = store.type.value,
                isActive = store.isActive
            )
        )
    }
}