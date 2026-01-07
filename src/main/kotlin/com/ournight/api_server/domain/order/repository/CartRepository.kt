package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.model.Cart
import com.ournight.api_server.domain.order.model.CartItem
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface CartRepository: JpaRepository<Cart, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Cart c LEFT JOIN FETCH c.items WHERE c.tableId = :tableId")
    fun findByTableIdWithLock(tableId: UUID): Cart?

    // 락 없이 조회 (단순 조회용)
    @Query("SELECT c FROM Cart c LEFT JOIN FETCH c.items WHERE c.tableId = :tableId")
    fun findByTableId(tableId: UUID): Cart?

}

