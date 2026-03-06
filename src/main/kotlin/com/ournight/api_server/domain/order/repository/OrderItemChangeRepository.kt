package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.domain.OrderItemChange
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface OrderItemChangeRepository : JpaRepository<OrderItemChange, UUID>