package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.domain.QOrder.order
import com.ournight.api_server.domain.order.domain.QOrderItem.orderItem
import com.ournight.api_server.domain.order.model.OrderCursor
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.store.domain.QStoreMenu.storeMenu
import com.ournight.api_server.domain.store.domain.QStore.store
import com.ournight.api_server.domain.store.domain.QStoreTable.storeTable
import com.querydsl.core.types.dsl.BooleanExpression

import com.querydsl.jpa.impl.JPAQueryFactory
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime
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

    @Query(
        """
        select distinct o from Order o
        join fetch o.storeTable st
        left join fetch o.orderItems oi
        left join fetch oi.menu m
        where o.store.id = :storeId
          and o.orderedAt >= :from and o.orderedAt < :to
        """
    )
    fun findAllPosOrdersInRange(
        @Param("storeId") storeId: UUID,
        @Param("from") from: LocalDateTime,
        @Param("to") to: LocalDateTime
    ): List<Order>


    @Query(
        """
        select distinct o from Order o
        join fetch o.storeTable st
        left join fetch o.orderItems oi
        left join fetch oi.menu m
        where o.store.id = :storeId
          and st.id = :tableId
          and o.orderedAt >= :from and o.orderedAt < :to
        order by o.tableOrderSequence asc, o.orderedAt asc
        """
    )
    fun findAllPosOrdersInRangeByTable(
        @Param("storeId") storeId: UUID,
        @Param("tableId") tableId: UUID,
        @Param("from") from: LocalDateTime,
        @Param("to") to: LocalDateTime
    ): List<Order>
}

interface OrderRepositoryCustom {
    fun findOrderWithDetails(orderId: UUID): Order?
    fun findByTableIdAndCommitId(tableId: UUID, commitId: UUID): Order?
    fun findHallOrdersPage(
        storeId: UUID,
        status: OrderStatus,
        cursor: OrderCursor?,
        limitPlusOne: Int,
    ): List<Order>

    fun findItemsByOrderIds(orderIds: List<UUID>): List<OrderItem>

    fun findKitchenOrdersPage(
        storeId: UUID,
        cursor: OrderCursor?,
        limitPlusOne: Int
    ): List<Order>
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

    override fun findHallOrdersPage(
        storeId: UUID,
        status: OrderStatus,
        cursor: OrderCursor?,
        limitPlusOne: Int,
    ): List<Order> {
        return queryFactory
            .selectFrom(order)
            .join(order.storeTable, storeTable).fetchJoin()
            .where(
                order.store.id.eq(storeId),
                order.status.eq(status),
                cursorPredicate(cursor)
            )
            .orderBy(order.orderedAt.desc(), order.id.desc())
            .limit(limitPlusOne.toLong())
            .fetch()
    }

    private fun cursorPredicate(cursor: OrderCursor?): BooleanExpression? {
        if (cursor == null) return null
        // (orderedAt < c.orderedAt) OR (orderedAt = c.orderedAt AND id < c.orderId)
        return order.orderedAt.lt(cursor.orderedAt)
            .or(order.orderedAt.eq(cursor.orderedAt).and(order.id.lt(cursor.orderId)))
    }

    override fun findItemsByOrderIds(orderIds: List<UUID>): List<OrderItem> {
        if (orderIds.isEmpty()) return emptyList()
        return queryFactory
            .selectFrom(orderItem)
            .join(orderItem.order, order).fetchJoin()
            .where(order.id.`in`(orderIds))
            .fetch()
    }

    override fun findKitchenOrdersPage(
        storeId: UUID,
        cursor: OrderCursor?,
        limitPlusOne: Int,
    ): List<Order> {
        return queryFactory
            .selectFrom(order)
            .join(order.storeTable, storeTable).fetchJoin()
            .where(
                order.store.id.eq(storeId),
                order.status.eq(OrderStatus.CONFIRMED),
                kitchenCursorPredicate(cursor) // 오름차순용 커서 조건
            )
            // 주방 현황: 먼저 들어온 주문(오래된 시간)이 먼저 보여야 함 (ASC)
            .orderBy(order.orderedAt.asc(), order.id.asc())
            .limit(limitPlusOne.toLong())
            .fetch()
    }

    private fun kitchenCursorPredicate(cursor: OrderCursor?): BooleanExpression? {
        if (cursor == null) return null
        return order.orderedAt.gt(cursor.orderedAt)
            .or(
                order.orderedAt.eq(cursor.orderedAt)
                    .and(order.id.gt(cursor.orderId))
            )
    }
}