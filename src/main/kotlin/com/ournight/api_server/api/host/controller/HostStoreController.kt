package com.ournight.api_server.api.host.controller

import com.ournight.api_server.api.host.dto.StoreCreateRequest
import com.ournight.api_server.domain.store.application.StoreService
import com.ournight.api_server.api.host.dto.StoreResponse
import com.ournight.api_server.api.host.dto.StoreUpdateRequest
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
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
        @LoginUser user: User,
        @RequestBody request: StoreCreateRequest
    ): ResponseEntity<StoreResponse> {
        val store = storeService.createStore(user, request)
        val response = StoreResponse(
            store.id!!,
            store.name,
            store.type.value,
            store.description,
        )
        return ResponseEntity.status(HttpStatus.CREATED).body(response)
    }

    // 삭제
    @DeleteMapping("/{id}")
    fun deleteStore(
        @LoginUser user: User,
        @PathVariable id: UUID
    ): ResponseEntity<Void> {
        return if (storeService.deleteStore(id)) {
            ResponseEntity.noContent().build()
        } else {
            ResponseEntity.notFound().build()
        }
    }

    // todo: 주점 생성 로직 후 구현
//    @PutMapping("/{storeId}")
//    fun updateStore(
//        @LoginUser user: User,
//        @PathVariable storeId: UUID,
//        @RequestBody request: StoreUpdateRequest
//    ): ResponseEntity<StoreResponse> {
//
//    }
//
//    @GetMapping
//    fun getAllStores(
//        @LoginUser user: User,
//    ): ResponseEntity<List<StoreResponse>> {
//
//    }
//
//    @GetMapping("/{id}")
//    fun getStoreById(
//        @LoginUser user: User,
//        @PathVariable id: UUID
//    ): ResponseEntity<StoreResponse> {
//
//    }
}