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
		name: String? = null,
		description: String? = null,
		category: String? = null,
		universityId: Long? = null,
		affiliation: String? = null,
		bankName: String? = null,
		accountNumber: String? = null,
		isActive: Boolean? = null,
		latitude: Double? = null,
		longitude: Double? = null
	): Store? {
		val store = storeRepository.findById(id).orElse(null) ?: return null
		
		name?.let { store.name = it }
		description?.let { store.description = it }
		category?.let { store.category = it }
		universityId?.let { store.universityId = it }
		affiliation?.let { store.affiliation = it }
		bankName?.let { store.bankName = it }
		accountNumber?.let { store.accountNumber = it }
		isActive?.let { store.isActive = it }
		latitude?.let { store.latitude = it }
		longitude?.let { store.longitude = it }
		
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

