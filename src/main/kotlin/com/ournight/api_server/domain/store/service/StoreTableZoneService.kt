package com.ournight.api_server.domain.store.service

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.model.StoreTableZone
import com.ournight.api_server.domain.store.repository.StoreTableZoneRepository
import com.ournight.api_server.domain.store.view.CreateStoreTableZoneCommand
import com.ournight.api_server.domain.store.view.StoreTableView
import com.ournight.api_server.domain.store.view.StoreTableZoneView
import com.ournight.api_server.domain.store.view.StoreTableZoneWithTablesView
import com.ournight.api_server.domain.store.view.UpdateStoreTableZoneCommand
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreTableZoneService(
    private val storeRepository: StoreRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeTableZoneRepository: StoreTableZoneRepository,
) {

    fun getZones(storeId: UUID): List<StoreTableZoneView> {
        return storeTableZoneRepository.findByStoreIdOrderByDisplayOrderAsc(storeId)
            .map { it.toView() }
    }


    @Transactional
    fun createZone(command: CreateStoreTableZoneCommand): StoreTableZoneView {
        val store = storeRepository.findById(command.storeId)
            .orElseThrow { IllegalArgumentException("가게를 찾을 수 없습니다.") }

        val exists = storeTableZoneRepository.existsByStoreIdAndName(command.storeId, command.name)
        require(!exists) { "이미 같은 이름의 구역이 있습니다." }

        val zone = storeTableZoneRepository.save(
            StoreTableZone(
                store = store,
                name = command.name,
                displayOrder = command.displayOrder,
                isActive = true,
            )
        )

        return zone.toView()
    }

    @Transactional
    fun updateZone(zoneId: UUID, command: UpdateStoreTableZoneCommand): StoreTableZoneView {
        val zone = storeTableZoneRepository.findById(zoneId)
            .orElseThrow { IllegalArgumentException("테이블 구역을 찾을 수 없습니다.") }

        zone.name = command.name
        zone.displayOrder = command.displayOrder
        zone.isActive = command.isActive

        return zone.toView()
    }

    @Transactional
    fun deleteZone(zoneId: UUID): Boolean {
        val zone = storeTableZoneRepository.findById(zoneId).orElse(null) ?: return false

        val hasAssignedTable = storeTableRepository.findByStoreIdOrderByTableNumberAsc(zone.store.id!!)
            .any { it.zone?.id == zoneId }

        require(!hasAssignedTable) { "테이블이 남아 있는 구역은 삭제할 수 없습니다." }

        storeTableZoneRepository.delete(zone)
        return true
    }

    private fun StoreTableZone.toView(): StoreTableZoneView =
        StoreTableZoneView(
            id = this.id!!,
            name = this.name,
            displayOrder = this.displayOrder,
            isActive = this.isActive,
        )
}