package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.Menu
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface MenuRepository : JpaRepository<Menu, UUID> {
	fun findByStoreId(storeId: UUID): List<Menu>
}

