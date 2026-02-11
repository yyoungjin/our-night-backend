package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.api.host.dto.StoreCreateRequest
import com.ournight.api_server.api.host.dto.StoreUpdateRequest
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.domain.StoreMenuStatus
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreMenuCategory
import com.ournight.api_server.domain.store.repository.StoreMenuCategoryRepository
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueMenuRepository
import com.ournight.api_server.domain.venue.service.VenueService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreService(
	private val storeRepository: StoreRepository,
	private val storeMenuRepository: StoreMenuRepository,
	private val storeMenuCategoryRepository: StoreMenuCategoryRepository,
	private val venueMenuRepository: VenueMenuRepository,
	private val venueService: VenueService,
) {
	fun getAllStores(): List<Store> {
		return storeRepository.findAll()
	}

	fun getStoreById(id: UUID): Store? {
		return storeRepository.findById(id).orElse(null)
	}

	// Client용: 활성화된 가게만 조회
	fun getActiveStores(): List<Store> {
		return storeRepository.findActiveStores()
	}

	fun searchStoresByName(name: String): List<Store> {
		return storeRepository.findByNameContaining(name)
	}

	@Transactional
	fun createStore(host: User, request: StoreCreateRequest): Store {
		if (request.closeTime.isBefore(request.openTime)) {
			throw BusinessException(ErrorCode.CLOUD_BE_OPEN)
		}

		val store = Store(
			name = request.name,
			description = request.description,
			type = StoreType.from(request.type),
			host = host,
			openTime = request.openTime,
			closeTime = request.closeTime,
		)
		val savedStore = storeRepository.save(store)
		return savedStore
	}

	@Transactional
	fun copyVenueMenusToStore(venue: Venue, store: Store) {

	}

	@Transactional
	fun updateStore(id: UUID, request: StoreUpdateRequest): Store? {
		val store = storeRepository.findById(id).orElse(null) ?: return null

		store.name = request.name
		store.description = request.description
		store.type = request.type
		store.bankName = request.bankName
		store.accountNumber = request.accountNumber
		store.isActive = request.isActive

		return storeRepository.save(store)
	}

	@Transactional
	fun deleteStore(id: UUID): Boolean {
		return if (storeRepository.existsById(id)) {
			storeRepository.deleteById(id)
			true
		} else {
			false
		}
	}

}

