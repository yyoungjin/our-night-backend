package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.StoreTable
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StoreTableRepository : JpaRepository<StoreTable, UUID> {
	fun findByStoreId(storeId: UUID): List<StoreTable>
	
	@EntityGraph(attributePaths = ["store"])
	@Query("SELECT st FROM StoreTable st WHERE st.id = :id")
	fun findByIdWithStore(@Param("id") id: UUID): StoreTable?
}

