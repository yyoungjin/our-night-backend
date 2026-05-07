package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime
import java.util.UUID

interface OrderItemRepository : JpaRepository<OrderItem, UUID> {

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.menu m
        where oi.order.id = :id
    """)
    fun findAllByOrderIdWithMenu(@Param("id") id: UUID): List<OrderItem>

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.order o
        join fetch oi.menu m
        where oi.id = :id
    """)
    fun findByIdWithOrderAndMenu(@Param("id") id: UUID): OrderItem?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.order o
        join fetch oi.menu m
        where oi.order.id = :id
    """)
    fun findAllByOrderIdForUpdate(@Param("id") id: UUID): List<OrderItem>

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.order o
        join fetch o.session s
        join fetch s.table t
        join fetch oi.menu m
        where t.store.id = :storeId
          and oi.status in :statuses
    """)
    fun findAllByStoreIdAndStatusIn(
        @Param("storeId") storeId: UUID,
        @Param("statuses") statuses: List<OrderItemStatus>
    ): List<OrderItem>

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.order o
        join fetch oi.menu m
        where o.id in :orderIds
        order by o.id asc, oi.id asc
    """)
    fun findAllByOrderIdIn(
        @Param("orderIds") orderIds: List<UUID>
    ): List<OrderItem>

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.menu m
        join fetch oi.order o 
        where o.id in :orderIds
            and m.requiresCooking = true
        order by o.id asc, m.sequence asc, oi.id asc
    """)
    fun findKitchenItemsByOrderIds(
        @Param("orderIds") orderIds: List<UUID>,
    ): List<OrderItem>

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.order o
        join fetch o.session s
        join fetch s.table t
        join fetch oi.menu m
        where t.store.id = :storeId
          and oi.status = :status
    """)
    fun findAllByStoreIdAndStatus(
        @Param("storeId") storeId: UUID,
        @Param("status") status: OrderItemStatus
    ): List<OrderItem>

    @Query("""
        select oi
        from OrderItem oi
        join fetch oi.order o
        join fetch o.session s
        join fetch s.table t
        join fetch oi.menu m
        where t.store.id = :storeId
          and o.status = :orderStatus
          and oi.status in :itemStatuses
          and o.orderedAt >= :from and o.orderedAt < :to
    """)
    fun findAllServingPending(
        @Param("storeId") storeId: UUID,
        @Param("orderStatus") orderStatus: OrderStatus,
        @Param("itemStatuses") itemStatuses: Collection<OrderItemStatus>,
        @Param("from") from: LocalDateTime,
        @Param("to") to: LocalDateTime,
    ): List<OrderItem>

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        delete from OrderItem oi
        where oi.id in (
            select oi2.id
            from OrderItem oi2
            where oi2.order.session.table.store.id = :storeId
        )
        """
    )
    fun deleteAllByStoreId(@Param("storeId") storeId: UUID): Int
}
