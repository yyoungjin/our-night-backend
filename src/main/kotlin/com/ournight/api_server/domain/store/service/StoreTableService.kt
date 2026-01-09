package com.ournight.api_server.domain.store.application

import com.ournight.api_server.api.host.dto.StoreInfo
import com.ournight.api_server.api.host.dto.StoreMenuResponse
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.api.host.dto.StoreTableCreateRequest
import com.ournight.api_server.api.host.dto.StoreTableDetailResponse
import com.ournight.api_server.api.host.dto.StoreTableResponse
import com.ournight.api_server.api.host.dto.StoreTableUpdateRequest
import com.ournight.api_server.domain.store.domain.MenuStatus
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreTableService(
	private val storeTableRepository: StoreTableRepository,
	private val storeRepository: StoreRepository,
	private val storeMenuRepository: StoreMenuRepository,

	@Value("\${app.client.base-url}")
	private val clientBaseUrl: String
) {

	fun findEntityById(id: UUID): StoreTable {
		return storeTableRepository.findById(id)
			.orElseThrow { IllegalArgumentException("존재하지 않는 테이블입니다.") }
	}

	fun getStoreTablesByStoreId(storeId: UUID): List<StoreTableResponse> {
		val tables = storeTableRepository.findByStoreId(storeId)
		return tables.map { table ->
			StoreTableResponse(
				id = table.id!!,
				tableNumber = table.tableNumber,
				capacity = table.capacity,
				qrLink = table.qrLink
			)
		}
	}

	// [Host용] 단순 테이블 조회 (가벼운 정보)
	fun getStoreTable(id: UUID): StoreTableResponse {
		val table = findEntityById(id)
		return StoreTableResponse(
			id = table.id!!,
			tableNumber = table.tableNumber,
			capacity = table.capacity,
			qrLink = table.qrLink
		)
	}

	// [Client용] QR 스캔 후 초기 진입 (무거운 정보: 가게+메뉴+테이블)
	fun getStoreTableDetail(id: UUID): StoreTableDetailResponse {

		val storeTable = storeTableRepository.findByIdWithStore(id)
			?: throw IllegalArgumentException("존재하지 않는 테이블입니다.")

		val store = storeTable.store
		val venue = store.venue

		// 메뉴 리스트 조회 (Entity List)
		val menuEntities = storeMenuRepository.findByStoreId(store.id!!)

		val menuDtos = menuEntities.map { menu ->
			StoreMenuResponse(
				id = menu.id!!,
				name = menu.name,
				salePrice = menu.salePrice,
				imageUrl = menu.imageUrl,
				status = menu.status,
			)
		}

		val storeInfo = StoreInfo(
			id = store.id!!,
			name = store.name,
			description = store.description,
			address = venue.address,
			category = store.type.name,
			bankName = store.bankName,
			accountNumber = store.accountNumber,
			isActive = store.isActive,
			latitude = venue.latitude,
			longitude = venue.longitude,
			menus = menuDtos
		)

		return StoreTableDetailResponse(
			id = storeTable.id!!,
			store = storeInfo,
			tableNumber = storeTable.tableNumber,
			xPosition = storeTable.xPosition,
			yPosition = storeTable.yPosition,
			capacity = storeTable.capacity,
			qrLink = storeTable.qrLink
		)
	}

	@Transactional
	fun createStoreTable(request: StoreTableCreateRequest): StoreTable? {
		val store = storeRepository.findById(request.storeId).orElse(null) ?: return null

		val newTable = StoreTable(
			store = store,
			tableNumber = request.tableNumber,
			xPosition = request.xPosition,
			yPosition = request.yPosition,
			capacity = request.capacity,
			qrLink = null
		)
		val savedTable = storeTableRepository.save(newTable)

		val generatedQrLink = "$clientBaseUrl/stores/${store.id}/tables/${savedTable.id}"

		savedTable.qrLink = generatedQrLink

		return savedTable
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

