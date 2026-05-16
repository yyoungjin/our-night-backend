package com.ournight.api_server.domain.store.dao

import com.ournight.api_server.domain.store.domain.QStore
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.user.model.User
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

interface StoreRepository : JpaRepository<Store, UUID>, StoreRepositoryCustom {
    @EntityGraph(attributePaths = ["timeSlots", "venue"])
    fun findDetailById(id: UUID): java.util.Optional<Store>

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = ["timeSlots", "venue"])
    fun findByHost(host: User): List<Store>

    @EntityGraph(attributePaths = ["timeSlots", "venue"])
    @Query(
        "SELECT s FROM Store s WHERE s.host = :host ORDER BY s.createdAt DESC NULLS LAST, s.id DESC",
    )
    fun findByHostOrderByNewestFirst(@Param("host") host: User): List<Store>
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

