package com.ournight.api_server.domain.store.api

import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.dto.StoreTableCreateRequest
import com.ournight.api_server.domain.store.dto.StoreTableDetailResponse
import com.ournight.api_server.domain.store.dto.StoreTableUpdateRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/store-tables")
class StoreTableController(
	private val storeTableService: StoreTableService
) {
	// 특정 store의 테이블 리스트 조회 (쿼리 파라미터로 storeId 전달)
	@GetMapping
	fun getStoreTablesByStoreId(@RequestParam storeId: UUID): ResponseEntity<List<StoreTable>> {
		val storeTables = storeTableService.getStoreTablesByStoreId(storeId)
		return ResponseEntity.ok(storeTables)
	}

	// 단건 조회 (Store 정보와 Menu 리스트 포함)
	@GetMapping("/{id}")
	fun getStoreTableById(@PathVariable id: UUID): ResponseEntity<StoreTableDetailResponse> {
		return storeTableService.getStoreTableDetailById(id)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 생성
	@PostMapping
	fun createStoreTable(@RequestBody request: StoreTableCreateRequest): ResponseEntity<StoreTable> {
		return storeTableService.createStoreTable(
			storeId = request.storeId,
			tableNumber = request.tableNumber,
			xPosition = request.xPosition,
			yPosition = request.yPosition,
			floor = request.floor,
			capacity = request.capacity,
			qrLink = request.qrLink
		)?.let {
			ResponseEntity.status(HttpStatus.CREATED).body(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 수정
	@PutMapping("/{id}")
	fun updateStoreTable(
		@PathVariable id: UUID,
		@RequestBody request: StoreTableUpdateRequest
	): ResponseEntity<StoreTable> {
		return storeTableService.updateStoreTable(
			id = id,
			tableNumber = request.tableNumber,
			xPosition = request.xPosition,
			yPosition = request.yPosition,
			floor = request.floor,
			capacity = request.capacity,
			qrLink = request.qrLink
		)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 삭제
	@DeleteMapping("/{id}")
	fun deleteStoreTable(@PathVariable id: UUID): ResponseEntity<Void> {
		return if (storeTableService.deleteStoreTable(id)) {
			ResponseEntity.noContent().build()
		} else {
			ResponseEntity.notFound().build()
		}
	}
}

