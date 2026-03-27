package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.session.view.TableMoveView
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
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreTableService(
	private val storeTableRepository: StoreTableRepository,
	private val storeRepository: StoreRepository,
	private val storeTableZoneRepository: StoreTableZoneRepository,
	private val tableSessionRepository: TableSessionRepository,

	@Value("\${app.client.base-url}")
	private val clientBaseUrl: String,

	) {
	// =----------------------------- hall table 관리 ------------------------------
	@Transactional
	fun clearTable(tableId: UUID) {
		val table = storeTableRepository.findById(tableId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }
		table.clear()
	}

	@Transactional
	fun moveTableState(fromTableId: UUID, toTableId: UUID, sessionId: UUID): TableMoveView {
		val fromTable = storeTableRepository.findById(fromTableId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }
		val toTable = storeTableRepository.findById(toTableId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }

		if (toTable.status != StoreTableStatus.VACANT) {
			throw BusinessException(ErrorCode.TABLE_NOT_VACANT)
		}

		fromTable.clear()
		toTable.occupy()

		return TableMoveView(
			sessionId = sessionId,
			fromTableId = fromTable.id!!,
			toTableId = toTable.id!!,
			fromTableStatus = fromTable.status.name,
			toTableStatus = toTable.status.name,
		)
	}

	@Transactional
	fun getTableForUpdate(tableId: UUID): StoreTable {
		return storeTableRepository.findByIdWithStoreForUpdate(tableId)
			?: throw BusinessException(ErrorCode.TABLE_NOT_FOUND)
	}

	fun getTable(tableId: UUID): StoreTable {
		return storeTableRepository.findById(tableId)
			.orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }
	}

	fun validateTableBelongsToStore(table: StoreTable, storeId: UUID) {
		if (table.store.id != storeId) {
			throw BusinessException(ErrorCode.TABLE_STORE_MISMATCH)
		}
	}

	// =----------------------------- host table 정의 ------------------------------

	fun getStoreTables(storeId: UUID): List<StoreTableView> {
		return storeTableRepository
			.findByStoreIdOrderByTableNumberAsc(storeId)
			.map { it.toView() }
	}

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
					qrImageUrl = item.qrImageUrl,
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
				existing.qrImageUrl = item.qrImageUrl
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
			qrImageUrl = this.qrImageUrl,
			zoneId = this.zone?.id,
			zoneName = this.zone?.name,
		)

}

