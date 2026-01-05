package com.ournight.api_server.domain.store.api

import com.ournight.api_server.domain.store.application.MenuService
import com.ournight.api_server.domain.store.domain.Menu
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/menus")
class MenuSimpleController(
	private val menuService: MenuService
) {
	// 메뉴 단건 조회 (메뉴 ID만으로 조회)
	@GetMapping("/{menuId}")
	fun getMenuById(@PathVariable menuId: UUID): ResponseEntity<Menu> {
		return menuService.getMenuById(menuId)?.let {
			ResponseEntity.ok(it)
		} ?: ResponseEntity.notFound().build()
	}
}

