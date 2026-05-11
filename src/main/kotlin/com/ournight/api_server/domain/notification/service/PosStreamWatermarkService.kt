package com.ournight.api_server.domain.notification.service

import com.ournight.api_server.domain.notification.PosStreamKey
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import java.util.UUID

const val POS_STREAM_WATERMARK_HEADER = "X-Pos-Stream-Watermark"

@Service
class PosStreamWatermarkService(
    private val redisTemplate: StringRedisTemplate,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun currentWatermark(storeId: UUID): String {
        val key = PosStreamKey.store(storeId)
        return try {
            redisTemplate.opsForStream<String, String>()
                .info(key)
                .lastGeneratedId()
                ?: "0-0"
        } catch (e: Exception) {
            logger.debug("Failed to read POS stream watermark: storeId={}, message={}", storeId, e.message)
            "0-0"
        }
    }

    fun <T> ok(storeId: UUID, body: T): ResponseEntity<T> =
        okWithWatermark(currentWatermark(storeId), body)

    fun <T> okWithWatermark(watermark: String, body: T): ResponseEntity<T> =
        ResponseEntity.ok()
            .header(POS_STREAM_WATERMARK_HEADER, watermark)
            .body(body)
}
