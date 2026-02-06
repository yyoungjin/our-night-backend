package com.ournight.api_server.domain.store.application

import com.ournight.api_server.api.customer.dto.CustomerMenuResponse
import com.ournight.api_server.api.customer.dto.StoreMenuCategoryResponse
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.StoreMenu
import org.springframework.data.repository.findByIdOrNull
import com.ournight.api_server.api.host.dto.StoreMenuCreateRequest
import com.ournight.api_server.api.host.dto.StoreMenuUpdateRequest
import com.ournight.api_server.domain.store.repository.StoreMenuCategoryRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreMenuService(
	private val storeMenuRepository: StoreMenuRepository,
	private val storeMenuCategoryRepository: StoreMenuCategoryRepository,
	private val storeRepository: StoreRepository,
	) {

	@Transactional(readOnly = true)
	fun getMenuAndCategoriesByStoreId(storeId: UUID): List<StoreMenuCategoryResponse> {

		validateStoreExists(storeId)

		// 1. 카테고리와 메뉴를 한방 쿼리로 조회
		val categories = storeMenuCategoryRepository.findAllWithMenusByStoreId(storeId)

		// 2. Entity -> DTO 변환
		return categories.map { category ->
			StoreMenuCategoryResponse(
				categoryId = category.id,
				categoryName = category.name,
				items = category.menus
					.map { menu ->
						CustomerMenuResponse(
							menuId = menu.id!!,
							name = menu.name,
							price = menu.salePrice,
							imageUrl = menu.imageUrl,
							description = menu.description,
							isRecommended = menu.isRecommended,
							isUnlimited = menu.isUnlimited,
							status = menu.status.name
						)
					}
			)
		}
	}

	@Transactional(readOnly = true)
	fun getLastUpdatedAtForStoreMenus(storeId: UUID): Instant {
		validateStoreExists(storeId)

		val menuMax = storeMenuRepository.findMaxUpdatedAtByStoreId(storeId) ?: Instant.EPOCH
		val catMax = storeMenuCategoryRepository.findMaxUpdatedAtByStoreId(storeId) ?: Instant.EPOCH
		return if (menuMax.isAfter(catMax)) menuMax else catMax
	}

	@Transactional
	fun createMenu(storeId: UUID, request: StoreMenuCreateRequest): StoreMenu {
		val store = storeRepository.findByIdOrNull(storeId)
			?: throw BusinessException(ErrorCode.STORE_NOT_FOUND)

		val category = storeMenuCategoryRepository.findByIdOrNull(request.categoryId)
			?: throw BusinessException(ErrorCode.CATEGORY_NOT_FOUND)

		if (category.store.id != store.id) {
			throw BusinessException(ErrorCode.CATEGORY_STORE_MISMATCH)
		}

		val storeMenu = StoreMenu(
			store = store,
			category = category,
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
	fun updateMenu(id: UUID, request: StoreMenuUpdateRequest): StoreMenu {
		val menu = storeMenuRepository.findByIdOrNull(id)
			?: throw BusinessException(ErrorCode.MENU_NOT_FOUND)

		if (request.categoryId != null && request.categoryId != menu.category.id) {
			val newCategory = storeMenuCategoryRepository.findByIdOrNull(request.categoryId)
				?: throw BusinessException(ErrorCode.CATEGORY_NOT_FOUND)

			if (newCategory.store.id != menu.store.id) {
				throw BusinessException(ErrorCode.CATEGORY_STORE_MISMATCH)
			}

			menu.category = newCategory
		}

		menu.name = request.name
		menu.salePrice = request.salePrice
		menu.description = request.description
		menu.imageUrl = request.imageUrl
		menu.sequence = request.sequence
		menu.isRecommended = request.isRecommended
		menu.isUnlimited = request.isUnlimited
		menu.status = request.status

		return storeMenuRepository.save(menu)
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




	// 단건 조회
	fun getMenuById(menuId: UUID): StoreMenu? {
		return storeMenuRepository.findByIdOrNull(menuId)
	}


	private fun validateStoreExists(storeId: UUID) {
		if (!storeRepository.existsById(storeId)) {
			throw BusinessException(ErrorCode.STORE_NOT_FOUND)
		}
	}
}

