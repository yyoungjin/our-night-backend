package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.api.host.dto.StoreMenuCreateRequest
import com.ournight.api_server.api.host.dto.StoreMenuUpdateRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreMenuService(
	private val storeMenuRepository: StoreMenuRepository,
	private val storeRepository: StoreRepository
) {
	@Transactional
	fun createMenu(storeId: UUID, request: StoreMenuCreateRequest): StoreMenu? {
		val store = storeRepository.findById(storeId).orElse(null) ?: return null

		val storeMenu = StoreMenu(
			store = store,
			name = request.name,
			salePrice = request.salePrice,
			description = request.description,
			imageUrl = request.imageUrl,
			sequence = request.sequence,
			isRecommended = request.isRecommended,
			isUnlimited = request.isUnlimited,
			status = request.status
		)
		return storeMenuRepository.save(storeMenu)
	}

	@Transactional
	fun updateMenu(id: UUID, request: StoreMenuUpdateRequest): StoreMenu? {
		val menu = storeMenuRepository.findById(id).orElse(null) ?: return null

		menu.name = request.name
		menu.salePrice = request.salePrice
		menu.description = request.description
		menu.imageUrl = request.imageUrl
		menu.sequence = request.sequence
		menu.isRecommended = request.isRecommended
		menu.isUnlimited = request.isUnlimited
		menu.status = request.status

		return storeMenuRepository.save(menu) // 명시적 저장
	}

	@Transactional
	fun deleteMenu(id: UUID): Boolean {
		return if (storeMenuRepository.existsById(id)) {
			storeMenuRepository.deleteById(id)
			true
		} else {
			false
		}
	}


	fun getMenusByStoreId(storeId: UUID): List<StoreMenu> {
		return storeMenuRepository.findByStoreId(storeId)
	}

	fun getMenuById(id: UUID): StoreMenu? {
		return storeMenuRepository.findById(id).orElse(null)
	}

}

