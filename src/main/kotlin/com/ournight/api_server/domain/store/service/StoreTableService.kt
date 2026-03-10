package com.ournight.api_server.domain.store.application

import com.ournight.api_server.api.customer.dto.CustomerStoreInfo
import com.ournight.api_server.api.customer.dto.CustomerTableResponse
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.repository.StoreTableZoneRepository
import com.ournight.api_server.domain.store.view.SaveStoreTableLayoutCommand
import com.ournight.api_server.domain.store.view.StoreTableView
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreTableService(
	private val storeTableRepository: StoreTableRepository,
	private val storeRepository: StoreRepository,
	private val redisTemplate: RedisTemplate<String, String>,
	private val storeTableZoneRepository: StoreTableZoneRepository,

	@Value("\${app.client.base-url}")
	private val clientBaseUrl: String,

) {
	// =----------------------------- hall table 관리 ------------------------------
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

	}

	fun validateTableStatusForOrder(tableId: UUID) {
		val table = storeTableRepository.findById(tableId)
			.orElseThrow { IllegalArgumentException("테이블을 찾을 수 없습니다.") }

		//  논리적 시간 체크 (Time Limit)
		if (table.isTimeExpired()) {
			throw IllegalStateException("이용 시간이 만료된 테이블입니다. 스탭에게 문의해주세요.")
		}
	}


	// =----------------------------- host table 정의 ------------------------------

	fun getStoreTablesByZone(storeId: UUID, zoneId: UUID): List<StoreTableView> {
		val zone = storeTableZoneRepository.findById(zoneId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_ZONE_NOT_FOUND) }

		require(zone.store.id == storeId) { "해당 가게의 테이블 구역이 아닙니다." }

		return storeTableRepository
			.findByStoreIdAndZoneIdOrderByTableNumberAsc(storeId, zoneId)
			.map { it.toView() }
	}

	@Transactional
	fun saveTableLayout(command: SaveStoreTableLayoutCommand): List<StoreTableView> {
		val store = storeRepository.findById(command.storeId)
			.orElseThrow { BusinessException(ErrorCode.STORE_NOT_FOUND) }

		if (command.tables.isEmpty()) {
			val existingTables = storeTableRepository.findByStoreIdOrderByTableNumberAsc(store.id!!)
			storeTableRepository.deleteAll(existingTables)
			return emptyList()
		}

		val requestedTableNumbers = command.tables.map { it.tableNumber }
		if (requestedTableNumbers.size != requestedTableNumbers.toSet().size) {
			throw BusinessException(ErrorCode.DUPLICATE_TABLE_NUMBER)
		}

		if (!command.tables.all { it.capacity > 0 }) {
			throw BusinessException(ErrorCode.INVALID_TABLE_CAPACITY)
		}

		val zoneIds = command.tables.map { it.zoneId }.toSet()
		val zones = storeTableZoneRepository.findAllById(zoneIds).associateBy { it.id!! }

		if (zones.size != zoneIds.size) {
			throw BusinessException(ErrorCode.TABLE_ZONE_NOT_FOUND)
		}

		zones.values.forEach { zone ->
			if (zone.store.id != store.id) {
				throw BusinessException(ErrorCode.TABLE_ZONE_STORE_MISMATCH)
			}
			if (!zone.isActive) {
				throw BusinessException(ErrorCode.TABLE_ZONE_INACTIVE)
			}
		}

		val existingTables = storeTableRepository.findByStoreIdOrderByTableNumberAsc(store.id!!)
		val existingTableMap = existingTables.associateBy { it.id!! }

		val requestedIds = command.tables.mapNotNull { it.id }.toSet()

		require(requestedIds.size == command.tables.count { it.id != null }) {
			"중복된 테이블 id가 포함되어 있습니다."
		}

		requestedIds.forEach { requestedId ->
			require(existingTableMap.containsKey(requestedId)) {
				"해당 가게에 속하지 않는 테이블이 포함되어 있습니다."
			}
		}

		val result = mutableListOf<StoreTable>()

		command.tables.forEach { item ->
			val zone = zones[item.zoneId]
				?: throw BusinessException(ErrorCode.TABLE_ZONE_NOT_FOUND)

			val table = if (item.id == null) {
				StoreTable(
					store = store,
					tableNumber = item.tableNumber,
					xPosition = item.xPosition,
					yPosition = item.yPosition,
					capacity = item.capacity,
					qrLink = null,
					zone = zone,
				).also { newTable ->
					storeTableRepository.save(newTable)
					newTable.qrLink = "$clientBaseUrl/stores/${store.id}/tables/${newTable.id}"
				}
			} else {
				val existing = existingTableMap[item.id]
					?: throw BusinessException(ErrorCode.TABLE_NOT_FOUND)

				existing.tableNumber = item.tableNumber
				existing.xPosition = item.xPosition
				existing.yPosition = item.yPosition
				existing.capacity = item.capacity
				existing.zone = zone
				existing
			}

			result.add(table)
		}

		val tablesToDelete = existingTables.filter { it.id!! !in requestedIds }
		if (tablesToDelete.isNotEmpty()) {
			storeTableRepository.deleteAll(tablesToDelete)
		}

		return result
			.sortedBy { it.tableNumber }
			.map { it.toView() }
	}


	private fun StoreTable.toView(): StoreTableView =
		StoreTableView(
			id = this.id!!,
			tableNumber = this.tableNumber,
			xPosition = this.xPosition,
			yPosition = this.yPosition,
			capacity = this.capacity,
			status = this.status.name,
			qrLink = this.qrLink,
			zoneId = this.zone?.id,
			zoneName = this.zone?.name,
		)

	// =----------------------------- 손님 테이블 점유 ------------------------------

	// QR 스캔 시 진입점: DB 상태 변경 + Redis 멤버십 등록 + 정보 반환
	@Transactional
	fun occupyTableAndGetInfo(tableId: UUID, userId: UUID): CustomerTableResponse {
		val storeTable = storeTableRepository.findByIdWithStoreForUpdate(tableId)
			?: throw BusinessException(ErrorCode.TABLE_NOT_FOUND)

		// 1. 비즈니스 로직 (상태 변경 및 세션 초기화)
		if (storeTable.isTimeExpired()) throw IllegalStateException("이용 만료")

		if (storeTable.status == StoreTableStatus.VACANT) {
			storeTable.occupy()
		}

		// 2. 가벼운 정보만 반환 (메뉴 제외)
		val store = storeTable.store
		val venue = store.venue


		validateOrOccupy(tableId, userId)

		val customerStoreInfo = CustomerStoreInfo(
			store.id,
			store.name,
			store.description,
			store.type,
			store.bankName,
			store.accountNumber,
		)
		return CustomerTableResponse(
			id = storeTable.id!!,
			tableNumber = storeTable.tableNumber,
			store = customerStoreInfo,
		)
	}

	// 주문/장바구니 수정 시 권한 확인용
	fun validateTableAccess(tableId: UUID, userId: UUID) {
		// 1. 테이블 상태가 유효한지 먼저 확인
		getValidatedTable(tableId)

		// 2. 이 유저가 해당 테이블의 멤버인지 Redis 확인
		val isMember = redisTemplate.opsForSet().isMember("$TABLE_OCCUPANTS_KEY$tableId", userId.toString())
		if (isMember != true) {
			throw IllegalStateException("해당 테이블에 대한 접근 권한이 없습니다. QR을 다시 스캔해주세요.")
		}
	}

	// --- [공통 내부 메서드] ---

	// 테이블 존재 여부와 이용 가능 상태(시간 만료 등)를 한 번에 검증
	private fun getValidatedTable(tableId: UUID): StoreTable {
		val table = storeTableRepository.findById(tableId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }

		if (table.isTimeExpired()) {
			// 시간이 만료되었다면 자동으로 VACANT 처리 로직을 넣거나 예외를 던짐
			throw IllegalStateException("이용 시간이 만료된 테이블입니다.")
		}
		return table
	}

	private val TABLE_OCCUPANTS_KEY = "table_occupants:"
	private val USER_TABLE_KEY = "user_current_table:"

	// 유저를 테이블 점유 멤버로 등록함
	fun validateOrOccupy(tableId: UUID, userId: UUID) {
		val tableKey = "$TABLE_OCCUPANTS_KEY$tableId"
		val userKey = "$USER_TABLE_KEY$userId"

		// 1. 유저의 현재 테이블 위치 확인 및 이동 차단
		val currentTableIdStr = redisTemplate.opsForValue().get(userKey)
		if (currentTableIdStr != null && currentTableIdStr != tableId.toString()) {
			throw IllegalStateException("이미 다른 테이블(${currentTableIdStr})을 이용 중입니다. 이동은 스탭에게 문의해주세요.")
		}

		val table = storeTableRepository.findById(tableId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }

		val remainingTtlSeconds: Long = redisTemplate.getExpire(tableKey) ?: -2L

		// 3. 시간 설정 로직
		if (remainingTtlSeconds < 0) {
			// [케이스 A] 최초 점유 (또는 세션 만료됨)
			val limitMinutes = table.store.timeLimit.toLong()
			val sessionDuration = java.time.Duration.ofMinutes(limitMinutes)

			// 테이블 멤버 추가 및 전체 세션 시간 설정
			redisTemplate.opsForSet().add(tableKey, userId.toString())
			redisTemplate.expire(tableKey, sessionDuration)

			// 유저 세션도 상점 기본 시간만큼 설정
			redisTemplate.opsForValue().set(userKey, tableId.toString(), sessionDuration)
		} else {
			// 기존 멤버 목록에 추가 (SADD는 멱등성 보장)
			redisTemplate.opsForSet().add(tableKey, userId.toString())

			// 나중에 합류한 유저도 기존 일행과 '동일한 시점'에 만료되도록 남은 시간(TTL)만큼만 설정
			redisTemplate.opsForValue().set(
				userKey,
				tableId.toString(),
				java.time.Duration.ofSeconds(remainingTtlSeconds)
			)
		}
	}
}

