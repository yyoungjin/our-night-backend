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
import com.ournight.api_server.domain.order.service.CartService
import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.domain.store.service.StoreTableStatus
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

/**
 * 테이블을 열어주는 것"이 아니라,
 * 손님이 다 먹고 나갔을 때 "테이블을 다시 빈 상태(VACANT)로 초기화"하여 다음 손님이 QR을 찍었을 때 새로운 세션이 시작되게 만드는 것으로 한정
 * */
@Service
@Transactional(readOnly = true)
class StoreTableService(
	private val storeTableRepository: StoreTableRepository,
	private val storeRepository: StoreRepository,
	private val storeMenuRepository: StoreMenuRepository,

	@Value("\${app.client.base-url}")
	private val clientBaseUrl: String,

	private val cartService: CartService
) {

	/**
	 * [Staff] 테이블 정리 (손님 퇴장)
	 * - DB: occupiedAt 초기화
	 * - Redis: 장바구니 즉시 삭제
	 */
	@Transactional
	fun clearTable(tableId: UUID) {
		val table = storeTableRepository.findById(tableId)
			.orElseThrow { IllegalArgumentException("테이블을 찾을 수 없습니다.") }

		// 1. DB 상태 초기화
		table.clear() // 엔티티 메서드 활용 (status=VACANT, occupiedAt=null)

		// 2. Redis 데이터 즉시 삭제
		cartService.clearCartSession(tableId)
	}

	fun validateTableStatusForOrder(tableId: UUID) {
		val table = storeTableRepository.findById(tableId)
			.orElseThrow { IllegalArgumentException("테이블을 찾을 수 없습니다.") }

		//  논리적 시간 체크 (Time Limit)
		if (table.isTimeExpired()) {
			throw IllegalStateException("이용 시간이 만료된 테이블입니다. 스탭에게 문의해주세요.")
		}
	}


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

	@Transactional
	fun getStoreTableDetail(tableId: UUID): StoreTableDetailResponse {

		val storeTable = storeTableRepository.findByIdWithStoreForUpdate(tableId)
			?: throw IllegalArgumentException("존재하지 않는 테이블입니다.")

		if (storeTable.isTimeExpired()) {
			throw IllegalStateException("이용 시간이 만료된 테이블입니다. 스탭에게 문의하여 테이블을 정리해주세요.")
		}

		if (storeTable.status == StoreTableStatus.VACANT) {
			storeTable.occupy() // DB 상태: OCCUPIED & occupiedAt = now()
			cartService.initializeSession(tableId, storeTable.store.timeLimit) // Redis 초기화
		}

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

