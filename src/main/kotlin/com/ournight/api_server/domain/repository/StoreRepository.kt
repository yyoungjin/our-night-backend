package com.ournight.api_server.domain.repository

import com.ournight.api_server.domain.entity.QStore
import com.ournight.api_server.domain.entity.Store
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

interface StoreRepository : JpaRepository<Store, Long>, StoreRepositoryCustom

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

