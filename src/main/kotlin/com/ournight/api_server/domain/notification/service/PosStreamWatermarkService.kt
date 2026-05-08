package com.ournight.api_server.domain.notification.service

import com.ournight.api_server.domain.notification.PosStreamKey
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import java.util.UUID

const val POS_STREAM_WATERMARK_HEADER = "X-Pos-Stream-Watermark"
private const val ZERO_STREAM_ID = "0-0"

@Service
class PosStreamWatermarkService(
    private val redisTemplate: StringRedisTemplate,
) {
    fun currentWatermark(storeId: UUID): String {
        return try {
            val info = redisTemplate.opsForStream<String, String>().info(PosStreamKey.store(storeId))
            info.lastGeneratedId() ?: info.lastEntryId() ?: ZERO_STREAM_ID
        } catch (_: Exception) {
            ZERO_STREAM_ID
        }
    }

    fun <T> ok(storeId: UUID, bodySupplier: () -> T): ResponseEntity<T> {
        val watermark = currentWatermark(storeId)
        val body = bodySupplier()
        return ResponseEntity.ok()
            .header(POS_STREAM_WATERMARK_HEADER, watermark)
            .body(body)
    }
}
