package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.OrderItemStatus
import org.springframework.data.repository.query.Param
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface OrderItemRepository : JpaRepository<OrderItem, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT oi FROM OrderItem oi
        JOIN FETCH oi.order o
        WHERE oi.id = :id
    """)
    fun findByIdWithOrderForUpdate(@Param("id") id: UUID): OrderItem?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT oi, o, m  
        FROM OrderItem oi
        JOIN FETCH oi.order o
        JOIN FETCH oi.menu m 
        WHERE oi.order.id = :id
    """)
    fun findAllByOrderIdForUpdate(@Param("id") id: UUID): List<OrderItem>

    @Query("SELECT oi.order.id FROM OrderItem oi WHERE oi.id = :id")
    fun findOrderIdByOrderItemId(@Param("id") id: UUID): UUID?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT oi, m 
        FROM OrderItem oi 
        JOIN FETCH oi.menu m 
        WHERE oi.id = :id
        """)
    fun findByIdWithMenuForUpdate(@Param("id") id: UUID): OrderItem?

    // 주방 현황 조회용 (READY, COOKING) - Table 정보까지 한 번에 로딩
    @Query("""
        SELECT oi, o, st  
        FROM OrderItem oi 
        JOIN FETCH oi.order o 
        JOIN FETCH o.storeTable st
        WHERE o.store.id = :storeId 
        AND oi.status IN :statuses
    """)
    fun findAllByStoreIdAndStatusIn(
        @Param("storeId") storeId: UUID,
        @Param("statuses") statuses: List<OrderItemStatus>
    ): List<OrderItem>

    @Query("""
        SELECT oi, o, st 
        FROM OrderItem oi 
        JOIN FETCH oi.order o 
        JOIN FETCH o.storeTable st
        WHERE o.store.id = :storeId 
        AND oi.status = :status
    """)
    fun findAllByStoreIdAndStatus(
        @Param("storeId") storeId: UUID,
        @Param("status") status: OrderItemStatus
    ): List<OrderItem>


    @Query("""
        SELECT oi, o, m 
        FROM OrderItem oi
        JOIN FETCH oi.order o
        JOIN FETCH o.storeTable
        JOIN FETCH oi.menu m 
        WHERE o.store.id = :storeId
          AND (
                m.requiresCooking = false
            OR (m.requiresCooking = true AND oi.status = :status)
          )
    """)
    fun findAllServingPending(
        @Param("storeId") storeId: UUID,
        @Param("status") status: OrderItemStatus
    ): List<OrderItem>


}