package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.api.host.dto.StoreTableCreateRequest
import com.ournight.api_server.api.host.dto.StoreTableUpdateRequest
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

//	fun getStoreTableDetailById(id: UUID): StoreTableDetailResponse? {
//		// Store를 함께 조회하여 N+1 문제 방지
//		val storeTable = storeTableRepository.findByIdWithStore(id) ?: return null
//
//		// Store 정보는 이미 로드됨 (fetch join)
//		val store = storeTable.store
//		val venue = store.venue
//
//		// 해당 Store의 Menu 리스트 가져오기
//		val menus = storeMenuRepository.findByStoreId(store.id!!)
//
//		val storeInfo = StoreInfo(
//			id = store.id,
//			name = store.name,
//			description = store.description,
//			address = venue.address,
//			category = store.type.value, // type.value 사용
//			bankName = store.bankName,
//			accountNumber = store.accountNumber,
//			isActive = store.isActive,
//			latitude = venue.latitude.toDouble(),
//			longitude = venue.longitude.toDouble(),
//			menus = menus
//		)
//
//		return StoreTableDetailResponse(
//			id = storeTable.id,
//			store = storeInfo,
//			tableNumber = storeTable.tableNumber,
//			xPosition = storeTable.xPosition,
//			yPosition = storeTable.yPosition,
//			capacity = storeTable.capacity,
//			qrLink = storeTable.qrLink,
//		)
//	}

	@Transactional
	fun createStoreTable(request: StoreTableCreateRequest): StoreTable? {
		val store = storeRepository.findById(request.storeId).orElse(null) ?: return null

		val storeTable = StoreTable(
			store = store,
			tableNumber = request.tableNumber,
			xPosition = request.xPosition,
			yPosition = request.yPosition,
			capacity = request.capacity,
			qrLink = request.qrLink
		)
		return storeTableRepository.save(storeTable)
	}

	@Transactional
	fun updateStoreTable(
		id: UUID,
		request: StoreTableUpdateRequest
	): StoreTable? {
		val storeTable = storeTableRepository.findById(id).orElse(null) ?: return null
		
		storeTable.tableNumber = request.tableNumber
		storeTable.xPosition = request.xPosition
		storeTable.yPosition = request.yPosition
		storeTable.capacity = request.capacity
		storeTable.qrLink = request.qrLink
		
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

