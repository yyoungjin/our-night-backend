package com.ournight.api_server.domain.notification.service

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Range
import org.springframework.data.redis.connection.stream.Consumer
import org.springframework.data.redis.connection.stream.MapRecord
import org.springframework.data.redis.connection.stream.ReadOffset
import org.springframework.data.redis.connection.stream.StreamOffset
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.stream.StreamListener
import org.springframework.data.redis.stream.StreamMessageListenerContainer
import org.springframework.data.redis.stream.Subscription
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@Service
class SseNotificationService(
    private val redisTemplate: StringRedisTemplate,
    private val streamContainer: StreamMessageListenerContainer<String, MapRecord<String, String, String>>,
    private val objectMapper: ObjectMapper
) {
    private val emitters = ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>>()
    private val logger = LoggerFactory.getLogger(javaClass)

    // StoreId -> Redis Subscription (구독 해제를 위해 저장)
    private val subscriptions = ConcurrentHashMap<String, Subscription>()

    @PostConstruct
    fun init() {
        streamContainer.start()
    }

    fun createTicket(storeId: UUID): String {
        val ticket = UUID.randomUUID().toString().replace("-", "")
        redisTemplate.opsForValue().set("ticket:$ticket", storeId.toString(), Duration.ofSeconds(10)) // 10초 후 자동 만료 (Short-lived)
        return ticket
    }

    //SSE subscription: 연결 수립
    fun subscribe(ticket: String, lastEventId: String?): SseEmitter {
        // 1. Ticket 검증 (One-time Use)
        val storeIdStr = redisTemplate.opsForValue().getAndDelete("ticket:$ticket")
            ?: throw IllegalArgumentException("Invalid or Expired Ticket")

        val emitter = SseEmitter(60 * 60 * 1000L) // 1시간 Timeout TODO: Nginx 설정과 맞춰야 함
        val streamKey = "notification:store:$storeIdStr"

        // 3. Emitter 등록 & Redis 리스닝 시작 (동기화 중요)
        registerEmitter(storeIdStr, emitter)

        // 4. Initial connection check (더미 데이터)
        sendToEmitter(emitter, "connect", "connected", "0-0")

        // 5. Replay Logic (네트워크 끊김 복구)
        if (!lastEventId.isNullOrBlank()) {
            replayMissingEvents(streamKey, lastEventId, emitter)
        }

        return emitter
    }

    private fun registerEmitter(storeId: String, emitter: SseEmitter) {
        // 콜백 설정 (완료/타임아웃/에러 시 제거)
        emitter.onCompletion { unregisterEmitter(storeId, emitter) }
        emitter.onTimeout {
            emitter.complete()
            unregisterEmitter(storeId, emitter)
        }
        emitter.onError { unregisterEmitter(storeId, emitter) }

        // compute 로직을 사용하여 원자성 보장
        emitters.compute(storeId) { _, list ->
            val newList = list ?: CopyOnWriteArrayList()
            newList.add(emitter)
            newList
        }

        // 구독이 없으면 시작
        if (!subscriptions.containsKey(storeId)) {
            startRedisSubscription(storeId)
        }
    }

    private fun unregisterEmitter(storeId: String, emitter: SseEmitter) {
        emitters.computeIfPresent(storeId) { _, list ->
            list.remove(emitter)
            if (list.isEmpty()) {  // 더 이상 듣는 사람이 없으면 Redis 구독 해제
                synchronized(subscriptions) {
                    subscriptions.remove(storeId)?.cancel()
                    logger.info("Redis Subscription Cancelled: storeId=$storeId")
                }
                null // Map에서 키 제거
            } else {
                list
            }
        }
    }


    private fun startRedisSubscription(storeId: String) {
        if (subscriptions.containsKey(storeId)) return

        val streamKey = "notification:store:$storeId"

        val listener = StreamListener<String, MapRecord<String, String, String>> { message ->
            try {
                val type = message.value["type"] ?: "UNKNOWN"
                val payload = message.value["payload"] ?: "{}"
                val id = message.id.toString()
                broadcast(storeId, type, payload, id) // 이 서버에 연결된 모든 단말기에게 전송 (Broadcasting)
            } catch (e: Exception) {
                logger.error("Error processing redis message", e)
            }
        }
        try {
            val subscription = streamContainer.receive(
                StreamOffset.create(streamKey, ReadOffset.latest()),
                listener
            )
            subscriptions[storeId] = subscription
            logger.info("Redis Subscription Started: storeId=$storeId")
        } catch (e: Exception) {
            logger.error("Failed to start redis subscription", e)
        }
    }

    private fun replayMissingEvents(streamKey: String, lastEventId: String, emitter: SseEmitter) {
        try {
            val range = Range.rightOpen(lastEventId, "+")
            val events = redisTemplate.opsForStream<String, String>().range(streamKey, range)

            events?.forEach { record ->
                val data = record.value
                sendToEmitter(emitter, data["type"] ?: "UNKNOWN", data["payload"] ?: "{}", record.id.toString())
            }
        } catch (e: Exception) { // ID가 너무 오래되어 삭제된 경우 등
            logger.warn("Replay failed for $streamKey ID: $lastEventId. Requesting Reload.")
            checkIfExpiredAndReload(streamKey, lastEventId, emitter)
        }
    }

    private fun checkIfExpiredAndReload(streamKey: String, lastEventId: String, emitter: SseEmitter) {
        // 현재 Stream의 가장 오래된 ID 조회
        val info = redisTemplate.opsForStream<String, String>().info(streamKey)
        val firstId = info.firstEntryId()

        // lastEventId < firstId 인지 비교
        if (firstId != null && lastEventId < firstId.toString()) {
            sendReloadSignal(emitter)
        }
    }

    private fun sendReloadSignal(emitter: SseEmitter) {
        sendToEmitter(emitter, "RELOAD_REQUIRED", "{}", "0-0")
    }

    private fun broadcast(storeId: String, name: String, data: String, id: String) {
        emitters[storeId]?.toList()?.forEach { emitter ->
            sendToEmitter(emitter, name, data, id)
        }
    }

    private fun sendToEmitter(emitter: SseEmitter, name: String, data: String, id: String) {
        try {
            emitter.send(
                SseEmitter.event()
                    .id(id)
                    .name(name)
                    .data(data)
                    .reconnectTime(2000) // 클라이언트에게 2초 후 재접속 시도하라고 힌트 줌
            )
        } catch (e: Exception) {
            logger.debug("Failed to send SSE event: ${e.message}")
            emitter.completeWithError(e)
        }
    }


    @Scheduled(fixedRate = 20000)
    fun sendHeartbeat() {
        emitters.forEach { (storeId, list) ->
            list.forEach { emitter ->
                try {
                    emitter.send(SseEmitter.event().comment("ping"))
                } catch (e: Exception) {
                    logger.debug("Heartbeat failed for store $storeId")
                }
            }
        }
    }
}