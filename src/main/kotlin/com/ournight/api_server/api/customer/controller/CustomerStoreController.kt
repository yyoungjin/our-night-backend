package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.CustomerStoreDetailResponse
import com.ournight.api_server.api.customer.dto.CustomerStoreSummaryResponse
import com.ournight.api_server.domain.store.application.StoreService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/client/stores")
class CustomerStoreController(
    private val storeService: StoreService,
) {
    // 1. 주점 목록 조회 (지도나 리스트용 - 가벼운 정보)
    @GetMapping
    fun getActiveStores(): ResponseEntity<List<CustomerStoreSummaryResponse>> {
        val stores = storeService.getActiveStores() // 활성화된 것만

        val response = stores.map { store ->
            CustomerStoreSummaryResponse(
                id = store.id!!,
                name = store.name,
                description = store.description,
                imageUrl = null,
                type = store.type.value,
                latitude = store.venue.latitude.toDouble(),
                longitude = store.venue.longitude.toDouble()
            )
        }
        return ResponseEntity.ok(response)
    }

    // 2. 주점 상세 조회 (입장 전 확인용 - 상세 정보)
    @GetMapping("/{storeId}")
    fun getStoreDetail(@PathVariable storeId: UUID): ResponseEntity<CustomerStoreDetailResponse> {
        val store = storeService.getStoreById(storeId)
            ?: return ResponseEntity.notFound().build()

        // 만약 비활성화된 가게라면 404 처리할 수도 있음
        if (!store.isActive) return ResponseEntity.notFound().build()

        val response = CustomerStoreDetailResponse(
            id = store.id!!,
            name = store.name,
            description = store.description,
            address = store.venue.address,
            bankName = store.bankName,
            accountNumber = store.accountNumber
        )
        return ResponseEntity.ok(response)
    }
}