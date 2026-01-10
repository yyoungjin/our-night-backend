package com.ournight.api_server.domain.notification.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.domain.notification.event.CookingRequestedEvent
import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import com.ournight.api_server.domain.notification.event.ServingRequestedEvent
import org.springframework.data.redis.connection.stream.StreamRecords
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

@Component
class StoreNotificationPublisher(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper
) {
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handlePaymentVerification(event: PaymentVerificationNeededEvent) {
        publishToStream(event.storeId, "HALL_PAYMENT", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleCookingRequest(event: CookingRequestedEvent) {
        publishToStream(event.storeId, "KITCHEN_COOK", event)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleServingRequest(event: ServingRequestedEvent) {
        publishToStream(event.storeId, "HALL_SERVE", event)
    }

    private fun publishToStream(storeId: UUID, type: String, payload: Any) {
        val streamKey = "notification:store:$storeId"

        val data = mapOf(
            "type" to type,
            "payload" to objectMapper.writeValueAsString(payload),
            "timestamp" to System.currentTimeMillis().toString()
        )

        redisTemplate.opsForStream<String, String>()
            .add(
                StreamRecords.newRecord()
                    .ofMap(data)
                    .withStreamKey(streamKey)
            )

        redisTemplate.opsForStream<String, String>().trim(streamKey, 1000)
    }
}