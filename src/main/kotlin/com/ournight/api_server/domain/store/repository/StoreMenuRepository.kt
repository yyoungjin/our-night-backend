package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.StoreMenu
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StoreMenuRepository : JpaRepository<StoreMenu, UUID> {
	fun findByStoreId(storeId: UUID): List<StoreMenu>

	@Query("SELECT m FROM StoreMenu m JOIN FETCH m.store WHERE m.id = :id")
	fun findByIdWithStore(id: UUID): StoreMenu?
}

