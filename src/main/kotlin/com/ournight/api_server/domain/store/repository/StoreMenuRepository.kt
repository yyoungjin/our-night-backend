package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.domain.store.domain.StoreMenu
import feign.Param
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface StoreMenuRepository : JpaRepository<StoreMenu, UUID> {
	fun findByStoreId(storeId: UUID): List<StoreMenu>

	@Query("SELECT m FROM StoreMenu m JOIN FETCH m.store WHERE m.id = :id")
	fun findByIdWithStore(storeId:UUID, tableId: UUID): StoreMenu?

	@Query("""
        SELECT m.id 
        FROM StoreMenu m 
        WHERE m.store.id = :storeId 
          AND m.id IN :menuIds 
          AND m.status = 'NOT_AVAILABLE'
    """)
	fun findUnavailableMenuIds(
		@Param("storeId") storeId: UUID,
		@Param("menuIds") menuIds: List<UUID>,
		@Param("status") status: MenuStatus = MenuStatus.NOT_AVAILABLE
	): List<UUID>

	@Query("SELECT m FROM StoreMenu m WHERE m.id IN :menuIds")
	fun findAllByIds(menuIds: List<UUID>): List<StoreMenu>
}

