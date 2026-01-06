package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.dto.StoreInfo
import com.ournight.api_server.domain.store.dto.StoreTableDetailResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreTableService(
	private val storeTableRepository: StoreTableRepository,
	private val storeRepository: StoreRepository,
	private val storeMenuRepository: StoreMenuRepository
) {
	fun getStoreTablesByStoreId(storeId: UUID): List<StoreTable> {
		return storeTableRepository.findByStoreId(storeId)
	}

	fun getStoreTableById(id: UUID): StoreTable? {
		return storeTableRepository.findById(id).orElse(null)
	}

	fun getStoreTableDetailById(id: UUID): StoreTableDetailResponse? {
		// Store를 함께 조회하여 N+1 문제 방지
		val storeTable = storeTableRepository.findByIdWithStore(id) ?: return null
		
		// Store 정보는 이미 로드됨 (fetch join)
		val store = storeTable.store
		
		// 해당 Store의 Menu 리스트 가져오기
		val menus = storeMenuRepository.findByStoreId(store.id!!)
		
		val storeInfo = StoreInfo(
			id = store.id,
			name = store.name,
			description = store.description,
			address = store.address,
			category = store.category.value,
			universityId = store.universityId,
			affiliation = store.affiliation,
			bankName = store.bankName,
			accountNumber = store.accountNumber,
			isActive = store.isActive,
			latitude = store.latitude,
			longitude = store.longitude,
			menus = menus
		)
		
		return StoreTableDetailResponse(
			id = storeTable.id,
			store = storeInfo,
			tableNumber = storeTable.tableNumber,
			xPosition = storeTable.xPosition,
			yPosition = storeTable.yPosition,
			floor = storeTable.floor,
			capacity = storeTable.capacity,
			qrLink = storeTable.qrLink,
			createdAt = storeTable.createdAt,
			updatedAt = storeTable.updatedAt
		)
	}

	@Transactional
	fun createStoreTable(
		storeId: UUID,
		tableNumber: Int,
		xPosition: Double = 0.0,
		yPosition: Double = 0.0,
		floor: Int = 1,
		capacity: Int = 4,
		qrLink: String? = null
	): StoreTable? {
		val store = storeRepository.findById(storeId).orElse(null) ?: return null
		
		val storeTable = StoreTable(
			id = null,
			store = store,
			tableNumber = tableNumber,
			xPosition = xPosition,
			yPosition = yPosition,
			floor = floor,
			capacity = capacity,
			qrLink = qrLink
		)
		
		return storeTableRepository.save(storeTable)
	}

	@Transactional
	fun updateStoreTable(
		id: UUID,
		tableNumber: Int,
		xPosition: Double = 0.0,
		yPosition: Double = 0.0,
		floor: Int = 1,
		capacity: Int = 4,
		qrLink: String? = null
	): StoreTable? {
		val storeTable = storeTableRepository.findById(id).orElse(null) ?: return null
		
		storeTable.tableNumber = tableNumber
		storeTable.xPosition = xPosition
		storeTable.yPosition = yPosition
		storeTable.floor = floor
		storeTable.capacity = capacity
		storeTable.qrLink = qrLink
		
		return storeTableRepository.save(storeTable)
	}

	@Transactional
	fun deleteStoreTable(id: UUID): Boolean {
		return if (storeTableRepository.existsById(id)) {
			storeTableRepository.deleteById(id)
			true
		} else {
			false
		}
	}
}

