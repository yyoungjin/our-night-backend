package com.ournight.api_server.domain.store.api

import com.ournight.api_server.domain.store.application.MenuService
import com.ournight.api_server.domain.store.domain.Menu
import com.ournight.api_server.domain.store.dto.MenuCreateRequest
import com.ournight.api_server.domain.store.dto.MenuUpdateRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/stores/{storeId}/menus")
class MenuController(
	private val menuService: MenuService
) {
	// 특정 store의 메뉴 리스트 조회
	@GetMapping
	fun getMenusByStoreId(@PathVariable storeId: UUID): ResponseEntity<List<Menu>> {
		val menus = menuService.getMenusByStoreId(storeId)
		return ResponseEntity.ok(menus)
	}

	// 단건 조회
	@GetMapping("/{menuId}")
	fun getMenuById(
		@PathVariable storeId: UUID,
		@PathVariable menuId: UUID
	): ResponseEntity<Menu> {
		return menuService.getMenuById(menuId)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 생성
	@PostMapping
	fun createMenu(
		@PathVariable storeId: UUID,
		@RequestBody request: MenuCreateRequest
	): ResponseEntity<Menu> {
		return menuService.createMenu(
			storeId = storeId,
			name = request.name,
			price = request.price,
			description = request.description,
			imageUrl = request.imageUrl,
			category = request.category,
			sequence = request.sequence,
			isRecommended = request.isRecommended,
			quantity = request.quantity,
			isUnlimited = request.isUnlimited,
			status = request.status
		)?.let {
			ResponseEntity.status(HttpStatus.CREATED).body(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 수정
	@PutMapping("/{menuId}")
	fun updateMenu(
		@PathVariable storeId: UUID,
		@PathVariable menuId: UUID,
		@RequestBody request: MenuUpdateRequest
	): ResponseEntity<Menu> {
		return menuService.updateMenu(
			id = menuId,
			name = request.name,
			price = request.price,
			description = request.description,
			imageUrl = request.imageUrl,
			category = request.category,
			sequence = request.sequence,
			isRecommended = request.isRecommended,
			quantity = request.quantity,
			isUnlimited = request.isUnlimited,
			status = request.status
		)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
	}

	// 삭제
	@DeleteMapping("/{menuId}")
	fun deleteMenu(
		@PathVariable storeId: UUID,
		@PathVariable menuId: UUID
	): ResponseEntity<Void> {
		return if (menuService.deleteMenu(menuId)) {
			ResponseEntity.noContent().build()
		} else {
			ResponseEntity.notFound().build()
		}
	}
}

