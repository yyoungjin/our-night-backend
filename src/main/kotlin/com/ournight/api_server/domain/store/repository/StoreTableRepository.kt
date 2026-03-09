package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.model.StoreTableStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StoreTableRepository : JpaRepository<StoreTable, UUID> {
	fun findByStoreId(storeId: UUID): List<StoreTable>

	@EntityGraph(attributePaths = ["store"])
	@Query("SELECT st FROM StoreTable st WHERE st.id = :storeTableId")
	fun findByStoreTableId(@Param("storeTableId") storeTableId: UUID): StoreTable?

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select st from StoreTable st join fetch st.store where st.id = :id")
	fun findByIdWithStoreForUpdate(@Param("id") id: UUID): StoreTable?

	fun findAllByStoreIdAndStatus(storeId: UUID, status: StoreTableStatus): List<StoreTable>

	fun findByStoreIdOrderByTableNumberAsc(storeId: UUID): List<StoreTable>

	fun findByStoreIdAndZoneIdOrderByTableNumberAsc(storeId: UUID, zoneId: UUID): List<StoreTable>
}

