package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.OrderItem
import feign.Param
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface OrderItemRepository : JpaRepository<OrderItem, UUID> {

    @Lock(LockModeType.OPTIMISTIC)
    @Query("SELECT oi FROM OrderItem oi JOIN FETCH oi.order WHERE oi.id = :id")
    fun findByIdWithOrder(@Param("id") id: UUID): OrderItem
}