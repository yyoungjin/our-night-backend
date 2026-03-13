package com.ournight.api_server.domain.notification.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.domain.notification.PosRole
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.CustomerCallEvent
import com.ournight.api_server.domain.notification.event.CustomerCallResolvedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.HallOrderItemIncreasedEvent
import com.ournight.api_server.domain.notification.event.HallPaymentResolvedEvent
import com.ournight.api_server.domain.notification.event.HallServeResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenCookResolvedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemCanceledEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemDecreasedEvent
import com.ournight.api_server.domain.notification.event.KitchenOrderItemIncreasedEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import org.springframework.data.redis.connection.stream.StreamRecords
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID


@Component
class PosNotificationPublisher(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handlePaymentVerification(event: PaymentVerificationNeededEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_PAYMENT", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCookingRequest(event: CookingRequestedEvent) {
        publishToStream(event.storeId, PosRole.KITCHEN, "KITCHEN_COOK", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleServingRequest(event: ServingRequestedEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_SERVE", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCustomerCall(event: CustomerCallEvent) {
        publishToStream(event.storeId, PosRole.HALL,  "CUSTOMER_CALL", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallPaymentResolved(event: HallPaymentResolvedEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_PAYMENT_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCallResolved(event: CustomerCallResolvedEvent) {
        publishToStream(event.storeId, PosRole.HALL, "CUSTOMER_CALL_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenCookResolved(event: KitchenCookResolvedEvent) {
        publishToStream(event.storeId, PosRole.KITCHEN, "KITCHEN_COOK_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallServeResolved(event: HallServeResolvedEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_SERVE_RESOLVED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallOrderItemCanceled(event: HallOrderItemCanceledEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_ORDER_ITEM_CANCELED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenOrderItemCanceled(event: KitchenOrderItemCanceledEvent) {
        publishToStream(event.storeId, PosRole.KITCHEN, "KITCHEN_ORDER_ITEM_CANCELED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallOrderItemIncreased(event: HallOrderItemIncreasedEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_ORDER_ITEM_INCREASED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenOrderItemIncreased(event: KitchenOrderItemIncreasedEvent) {
        publishToStream(event.storeId, PosRole.KITCHEN, "KITCHEN_ORDER_ITEM_INCREASED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleHallOrderItemDecreased(event: HallOrderItemDecreasedEvent) {
        publishToStream(event.storeId, PosRole.HALL, "HALL_ORDER_ITEM_DECREASED", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleKitchenOrderItemDecreased(event: KitchenOrderItemDecreasedEvent) {
        publishToStream(event.storeId, PosRole.KITCHEN, "KITCHEN_ORDER_ITEM_DECREASED", event)
    }

    private val touchedKeys = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private fun publishToStream(storeId: UUID, role: PosRole, type: String, payload: Any) {
        val key = PosRole.streamKey(storeId, role)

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