package com.ournight.api_server.domain.notification.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.domain.notification.PosStreamKey
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.CustomerCallEvent
import com.ournight.api_server.domain.notification.event.CustomerCallResolvedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.OrdersReassignedToSessionEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import com.ournight.api_server.domain.notification.event.TableSummaryChangedEvent
import org.springframework.data.redis.connection.stream.StreamRecords
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Component
class PosNotificationPublisher(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {
    private val touchedKeys = ConcurrentHashMap<String, Boolean>()

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handlePaymentVerification(event: PaymentVerificationNeededEvent) {
        publishToStoreStream(event.storeId, "HALL_PAYMENT", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCookingRequest(event: CookingRequestedEvent) {
        publishToStoreStream(event.storeId, "KITCHEN_COOK", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleServingRequest(event: ServingRequestedEvent) {
        publishToStoreStream(event.storeId, "HALL_SERVE", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCustomerCall(event: CustomerCallEvent) {
        publishToStoreStream(event.storeId, "CUSTOMER_CALL", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallPaymentResolved(event: HallPaymentResolvedEvent) {
        publishToStoreStream(event.storeId, "HALL_PAYMENT_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCallResolved(event: CustomerCallResolvedEvent) {
        publishToStoreStream(event.storeId, "CUSTOMER_CALL_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenCookResolved(event: KitchenCookResolvedEvent) {
        publishToStoreStream(event.storeId, "KITCHEN_COOK_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallServeResolved(event: HallServeResolvedEvent) {
        publishToStoreStream(event.storeId, "HALL_SERVE_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallOrderItemCanceled(event: HallOrderItemCanceledEvent) {
        publishToStoreStream(event.storeId, "HALL_ORDER_ITEM_CANCELED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenOrderItemCanceled(event: KitchenOrderItemCanceledEvent) {
        publishToStoreStream(event.storeId, "KITCHEN_ORDER_ITEM_CANCELED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallOrderItemDecreased(event: HallOrderItemDecreasedEvent) {
        publishToStoreStream(event.storeId, "HALL_ORDER_ITEM_DECREASED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenOrderItemDecreased(event: KitchenOrderItemDecreasedEvent) {
        publishToStoreStream(event.storeId, "KITCHEN_ORDER_ITEM_DECREASED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleOrdersReassigned(event: OrdersReassignedToSessionEvent) {
        publishToStoreStream(event.storeId, "ORDERS_REASSIGNED_TO_SESSION", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleTableSummaryChanged(event: TableSummaryChangedEvent) {
        publishToStoreStream(event.storeId, "TABLE_SUMMARY_CHANGED", event)
    }

    private fun publishToStoreStream(storeId: UUID, type: String, payload: Any) {
        val key = PosStreamKey.store(storeId)

        val data = mapOf(
            "type" to type,
            "payload" to objectMapper.writeValueAsString(payload),
            "timestamp" to System.currentTimeMillis().toString()
        )

        redisTemplate.opsForStream<String, String>()
            .add(
                StreamRecords.newRecord()
                    .ofMap(data)
                    .withStreamKey(key)
            )

        touchedKeys[key] = true
    }

    @Scheduled(fixedRate = 2000)
    fun trimStreams() {
        touchedKeys.keys.forEach { key ->
            try {
                redisTemplate.opsForStream<String, String>().trim(key, 1000)
            } catch (_: Exception) {
            } finally {
                touchedKeys.remove(key)
            }
        }
    }
}