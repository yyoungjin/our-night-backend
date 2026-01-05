package com.ournight.api_server.domain.store.api

import com.ournight.api_server.domain.store.application.StoreService
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.dto.StoreCreateRequest
import com.ournight.api_server.domain.store.dto.StoreUpdateRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/stores")
class StoreController(
	private val storeService: StoreService
) {
	// 전체 조회
	@GetMapping
	fun getAllStores(): ResponseEntity<List<Store>> {
		return ResponseEntity.ok(storeService.getAllStores())
	}

	// 단건 조회
	@GetMapping("/{id}")
	fun getStoreById(@PathVariable id: UUID): ResponseEntity<Store> {
		return storeService.getStoreById(id)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 생성
	@PostMapping
	fun createStore(@RequestBody request: StoreCreateRequest): ResponseEntity<Store> {
		val store = Store(
			id = null,
			name = request.name,
			description = request.description,
			address = request.address,
			category = request.category,
			universityId = request.universityId,
			affiliation = request.affiliation,
			bankName = request.bankName,
			accountNumber = request.accountNumber,
			isActive = request.isActive,
			latitude = request.latitude,
			longitude = request.longitude
		)
		return ResponseEntity.status(HttpStatus.CREATED).body(storeService.createStore(store))
	}

	// 수정
	@PutMapping("/{id}")
	fun updateStore(
		@PathVariable id: UUID,
		@RequestBody request: StoreUpdateRequest
	): ResponseEntity<Store> {
		return storeService.updateStore(
			id,
			request.name,
			request.description,
			request.address,
			request.category,
			request.universityId,
			request.affiliation,
			request.bankName,
			request.accountNumber,
			request.isActive,
			request.latitude,
			request.longitude
		)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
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
}

