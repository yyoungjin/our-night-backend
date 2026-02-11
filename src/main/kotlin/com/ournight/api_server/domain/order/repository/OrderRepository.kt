package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.QOrder.order
import com.ournight.api_server.domain.order.domain.QOrderItem.orderItem
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.store.domain.QStoreMenu.storeMenu
import com.ournight.api_server.domain.store.domain.QStore.store
import com.ournight.api_server.domain.store.domain.QStoreTable.storeTable

import com.querydsl.jpa.impl.JPAQueryFactory
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

interface OrderRepository : JpaRepository<Order, UUID>, OrderRepositoryCustom {
    // 홀 입금 확인 대기 조회용 (PENDING_PAYMENT)
    @Query("""
        SELECT o FROM Order o 
        JOIN FETCH o.storeTable 
        WHERE o.store.id = :storeId 
        AND o.status = :status
        ORDER BY o.orderedAt ASC
    """)
    fun findAllByStoreIdAndStatus(
        @Param("storeId") storeId: UUID,
        @Param("status") status: OrderStatus
    ): List<Order>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o FROM Order o
        WHERE o.id = :id
    """)
    fun findByIdForUpdate(@Param("id") id: UUID): Order?
}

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