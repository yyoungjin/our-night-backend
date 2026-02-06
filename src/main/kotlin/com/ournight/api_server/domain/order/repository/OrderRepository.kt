package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.QOrder.order
import com.ournight.api_server.domain.order.domain.QOrderItem.orderItem
import com.ournight.api_server.domain.store.domain.QStoreMenu.storeMenu
import com.ournight.api_server.domain.store.domain.QStore.store
import com.ournight.api_server.domain.store.domain.QStoreTable.storeTable

import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

interface OrderRepository : JpaRepository<Order, UUID>, OrderRepositoryCustom

interface OrderRepositoryCustom {
    fun findOrderWithDetails(orderId: UUID): Order?
    fun findByTableIdAndCommitId(tableId: UUID, commitId: UUID): Order?
}

@Repository
class OrderRepositoryImpl(
    private val queryFactory: JPAQueryFactory
) : OrderRepositoryCustom {

    override fun findOrderWithDetails(orderId: UUID): Order? {
        return queryFactory
            .selectFrom(order)
            .join(order.store, store).fetchJoin()           // N:1 Fetch Join
            .join(order.storeTable, storeTable).fetchJoin() // N:1 Fetch Join
            .leftJoin(order.orderItems, orderItem).fetchJoin() // 1:N Fetch Join
            .join(orderItem.menu, storeMenu).fetchJoin()         // 1:N -> N:1 Fetch Join
            .where(order.id.eq(orderId))
            .distinct()
            .fetchOne()
    }

    override fun findByTableIdAndCommitId(tableId: UUID, commitId: UUID): Order? {
        return queryFactory
            .selectFrom(order)
            .where(
                order.storeTable.id.eq(tableId),
                order.commitId.eq(commitId)
            )
            .fetchOne()
    }
}