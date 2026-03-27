package com.ournight.api_server.domain.notification.service

import com.ournight.api_server.domain.notification.event.TableSummaryChangedEvent
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID

@Component
class TableSummaryEventFactory(
    private val storeTableRepository: StoreTableRepository,
    private val tableSessionRepository: TableSessionRepository,
    private val orderRepository: OrderRepository,
) {
    fun create(tableId: UUID): TableSummaryChangedEvent {
        val table = storeTableRepository.findById(tableId)
            .orElseThrow { BusinessException(ErrorCode.TABLE_NOT_FOUND) }

        val activeSession = tableSessionRepository.findActiveSessionByTableId(tableId)
        val now = LocalDateTime.now()

        val sessionOrders = if (activeSession == null) {
            emptyList()
        } else {
            orderRepository.findBySessionIds(listOf(activeSession.id!!))
        }

        val servedOrderCount = sessionOrders.count { it.status == OrderStatus.COMPLETED }
        val confirmedOrderCount = sessionOrders.count { it.status == OrderStatus.CONFIRMED }
        val totalAmount = sessionOrders
            .filter { it.status != OrderStatus.CANCELED }
            .fold(BigDecimal.ZERO) { acc, order -> acc + order.totalAmount }

        val remainingMinutes = activeSession?.expiresAt?.let {
            Duration.between(now, it).toMinutes().coerceAtLeast(0)
        }

        return TableSummaryChangedEvent(
            storeId = table.store.id!!,
            tableId = table.id!!,
            tableNumber = table.tableNumber,
            status = table.status,
            sessionId = activeSession?.id,
            servedOrderCount = servedOrderCount,
            confirmedOrderCount = confirmedOrderCount,
            remainingMinutes = remainingMinutes,
            totalAmount = totalAmount,
        )
    }
}