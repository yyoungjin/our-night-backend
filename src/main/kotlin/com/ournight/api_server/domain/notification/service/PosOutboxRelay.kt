package com.ournight.api_server.domain.notification.service

import com.ournight.api_server.domain.notification.PosStreamKey
import com.ournight.api_server.domain.notification.model.PosEventOutbox
import com.ournight.api_server.domain.notification.repository.PosEventOutboxRepository
import org.slf4j.LoggerFactory
import org.springframework.data.redis.connection.stream.StreamRecords
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.concurrent.ConcurrentHashMap

@Component
class PosOutboxRelay(
    private val redisTemplate: StringRedisTemplate,
    private val outboxRepository: PosEventOutboxRepository,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val touchedKeys = ConcurrentHashMap<String, Boolean>()
    private val streamMaxLen = 10_000L
    private val batchSize = 100

    @Scheduled(fixedDelay = 500)
    @Transactional
    fun publishPendingEvents() {
        val events = outboxRepository.lockPublishable(batchSize)
        if (events.isEmpty()) return

        events.forEach { event ->
            try {
                val streamId = publishToRedis(event)
                event.markPublished(streamId)
            } catch (e: Exception) {
                event.markFailed(e)
                logger.warn(
                    "Failed to publish POS outbox event: id={} storeId={} type={} attempts={}",
                    event.id,
                    event.storeId,
                    event.eventType,
                    event.attempts,
                )
            }
        }
    }

    private fun publishToRedis(event: PosEventOutbox): String {
        val key = PosStreamKey.store(event.storeId)
        val data = mapOf(
            "eventId" to event.id.toString(),
            "type" to event.eventType,
            "payload" to event.payload,
            "timestamp" to event.createdAt.toEpochMilli().toString(),
        )

        val recordId = redisTemplate.opsForStream<String, String>()
            .add(
                StreamRecords.newRecord()
                    .ofMap(data)
                    .withStreamKey(key)
            )

        touchedKeys[key] = true
        return recordId?.value ?: "0-0"
    }

    @Scheduled(fixedRate = 2000)
    fun trimStreams() {
        touchedKeys.keys.forEach { key ->
            try {
                redisTemplate.opsForStream<String, String>().trim(key, streamMaxLen)
            } catch (_: Exception) {
            } finally {
                touchedKeys.remove(key)
            }
        }
    }
}
