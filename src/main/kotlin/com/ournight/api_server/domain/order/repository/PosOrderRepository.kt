package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.Order
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime
import java.util.UUID

interface PosOrderRepository : JpaRepository<Order, UUID> {

    @Query(
        """
        select o from Order o
        join fetch o.storeTable st
        where o.store.id = :storeId
          and o.orderedAt >= :from and o.orderedAt < :to
        """
    )
    fun findAllInTimeRange(
        @Param("storeId") storeId: UUID,
        @Param("from") from: LocalDateTime,
        @Param("to") to: LocalDateTime
    ): List<Order>

    @Query(
        """
        select o from Order o
        join fetch o.storeTable st
        where o.store.id = :storeId
          and st.id = :tableId
          and o.orderedAt >= :from and o.orderedAt < :to
        order by o.tableOrderSequence asc, o.orderedAt asc
        """
    )
    fun findAllInTimeRangeByTable(
        @Param("storeId") storeId: UUID,
        @Param("tableId") tableId: UUID,
        @Param("from") from: LocalDateTime,
        @Param("to") to: LocalDateTime
    ): List<Order>
}