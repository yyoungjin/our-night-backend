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

    @Lock(LockModeType.OPTIMISTIC)
    @Query("SELECT oi FROM OrderItem oi JOIN FETCH oi.order o JOIN FETCH o.orderItems WHERE oi.id = :id")
    fun findByIdWithOrder(@Param("id") id: UUID): OrderItem

    // 주방 현황 조회용 (READY, COOKING) - Table 정보까지 한 번에 로딩
    @Query("""
        SELECT oi FROM OrderItem oi 
        JOIN FETCH oi.order o 
        JOIN FETCH o.storeTable 
        WHERE o.store.id = :storeId 
        AND oi.status IN :statuses
    """)
    fun findAllByStoreIdAndStatusIn(
        @Param("storeId") storeId: UUID,
        @Param("statuses") statuses: List<OrderItemStatus>
    ): List<OrderItem>

    @Query("""
        SELECT oi FROM OrderItem oi 
        JOIN FETCH oi.order o 
        JOIN FETCH o.storeTable 
        WHERE o.store.id = :storeId 
        AND oi.status = :status
    """)
    fun findAllByStoreIdAndStatus(
        @Param("storeId") storeId: UUID,
        @Param("status") status: OrderItemStatus
    ): List<OrderItem>
}