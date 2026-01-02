package com.ournight.api_server.store

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class StoreService(
	private val storeRepository: StoreRepository
) {
	fun getAllStores(): List<Store> {
		return storeRepository.findAll()
	}

	fun getStoreById(id: Long): Store? {
		return storeRepository.findById(id).orElse(null)
	}

	fun getActiveStores(): List<Store> {
		return storeRepository.findActiveStores()
	}

	fun searchStoresByName(name: String): List<Store> {
		return storeRepository.findByNameContaining(name)
	}

	@Transactional
	fun createStore(store: Store): Store {
		return storeRepository.save(store)
	}

	@Transactional
	fun updateStore(
		id: Long,
		name: String,
		description: String = "",
		category: StoreCategory = StoreCategory.FESTIVAL,
		universityId: Long? = null,
		affiliation: String = "",
		bankName: String = "",
		accountNumber: String = "",
		isActive: Boolean = true,
		latitude: Double = 0.0,
		longitude: Double = 0.0
	): Store? {
		val store = storeRepository.findById(id).orElse(null) ?: return null
		
		store.name = name
		store.description = description
		store.category = category
		store.universityId = universityId
		store.affiliation = affiliation
		store.bankName = bankName
		store.accountNumber = accountNumber
		store.isActive = isActive
		store.latitude = latitude
		store.longitude = longitude
		
		return storeRepository.save(store)
	}

	@Transactional
	fun deleteStore(id: Long): Boolean {
		return if (storeRepository.existsById(id)) {
			storeRepository.deleteById(id)
			true
		} else {
			false
		}
	}
}

