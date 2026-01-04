package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.MenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Menu
import com.ournight.api_server.domain.store.domain.MenuCategory
import com.ournight.api_server.domain.store.domain.MenuStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class MenuService(
	private val menuRepository: MenuRepository,
	private val storeRepository: StoreRepository
) {
	fun getMenusByStoreId(storeId: UUID): List<Menu> {
		return menuRepository.findByStoreId(storeId)
	}

	fun getMenuById(id: UUID): Menu? {
		return menuRepository.findById(id).orElse(null)
	}

	@Transactional
	fun createMenu(
		storeId: UUID,
		name: String,
		price: Int,
		description: String? = null,
		imageUrl: String? = null,
		category: MenuCategory,
		sequence: Int = 0,
		isRecommended: Boolean = false,
		quantity: Int = 0,
		isUnlimited: Boolean = false,
		status: MenuStatus = MenuStatus.ON_SALE
	): Menu? {
		val store = storeRepository.findById(storeId).orElse(null) ?: return null
		
		val menu = Menu(
			id = null,
			store = store,
			name = name,
			price = price,
			description = description,
			imageUrl = imageUrl,
			category = category,
			sequence = sequence,
			isRecommended = isRecommended,
			quantity = quantity,
			isUnlimited = isUnlimited,
			status = status
		)
		
		return menuRepository.save(menu)
	}

	@Transactional
	fun updateMenu(
		id: UUID,
		name: String,
		price: Int,
		description: String? = null,
		imageUrl: String? = null,
		category: MenuCategory,
		sequence: Int = 0,
		isRecommended: Boolean = false,
		quantity: Int = 0,
		isUnlimited: Boolean = false,
		status: MenuStatus = MenuStatus.ON_SALE
	): Menu? {
		val menu = menuRepository.findById(id).orElse(null) ?: return null
		
		menu.name = name
		menu.price = price
		menu.description = description
		menu.imageUrl = imageUrl
		menu.category = category
		menu.sequence = sequence
		menu.isRecommended = isRecommended
		menu.quantity = quantity
		menu.isUnlimited = isUnlimited
		menu.status = status
		
		return menuRepository.save(menu)
	}

	@Transactional
	fun deleteMenu(id: UUID): Boolean {
		return if (menuRepository.existsById(id)) {
			menuRepository.deleteById(id)
			true
		} else {
			false
		}
	}
}

