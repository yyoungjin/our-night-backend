package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.api.host.dto.StoreCreateRequest
import com.ournight.api_server.api.host.dto.StoreUpdateRequest
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueMenuRepository
import com.ournight.api_server.domain.venue.repository.VenueRepository
import com.ournight.api_server.domain.venue.service.VenueService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreService(
	private val storeRepository: StoreRepository,
	private val storeMenuRepository: StoreMenuRepository,
	private val venueRepository: VenueRepository,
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
		// Venue 획득 전략
		val venue: Venue = when (request.type) {
			StoreType.RENTAL -> {
				val existing = venueService.getVenue(request.venueId!!) // 기존 제휴 가게 사용
				if (!existing.isPartner) throw IllegalArgumentException("제휴 가게가 아닙니다.")
				existing
			}
			StoreType.FESTIVAL -> {
				venueService.createTemporaryVenue(request.newVenue!!)
			}
		}

		val store = Store(
			name = request.name,
			description = request.description,
			type = request.type,
			host = host,
			venue = venue,
			bankName = request.bankName,
			accountNumber = request.accountNumber
		)
		val savedStore = storeRepository.save(store)

		if (request.type == StoreType.RENTAL) {
			copyVenueMenusToStore(venue, savedStore)
		}

		return savedStore
	}

	private fun copyVenueMenusToStore(venue: Venue, store: Store) {
		val venueMenus = venueMenuRepository.findAllByVenueId(venue.id!!)

		if (venueMenus.isEmpty()) return

		val storeMenus = venueMenus.mapIndexed { index, venueMenu ->
			StoreMenu(
				store = store,
				venueMenu = venueMenu, // 원본 링크 연결
				name = venueMenu.name,
				salePrice = venueMenu.price,
				imageUrl = venueMenu.imageUrl,
				sequence = index, // 기본 정렬 순서 부여
				description = "기본 메뉴", // 필요시 원본 설명 추가 가능
				isRecommended = false,
				isUnlimited = false
			)
		}

		storeMenuRepository.saveAll(storeMenus)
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

