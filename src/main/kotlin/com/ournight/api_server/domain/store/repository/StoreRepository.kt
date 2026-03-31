package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.QStore
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.user.model.User
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

interface StoreRepository : JpaRepository<Store, UUID>, StoreRepositoryCustom {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = ["timeSlots", "venue"])
    fun findByHost(host: User): List<Store>
}

interface StoreRepositoryCustom {
	fun findActiveStores(): List<Store>
	fun findByNameContaining(name: String): List<Store>
}

@Repository
class StoreRepositoryImpl(
	private val queryFactory: JPAQueryFactory
) : StoreRepositoryCustom {

	override fun findActiveStores(): List<Store> {
		val store = QStore.store
		return queryFactory
			.selectFrom(store)
			.where(store.isActive.eq(true))
			.fetch()
	}

	override fun findByNameContaining(name: String): List<Store> {
		val store = QStore.store
		return queryFactory
			.selectFrom(store)
			.where(store.name.containsIgnoreCase(name))
			.fetch()
	}
}

