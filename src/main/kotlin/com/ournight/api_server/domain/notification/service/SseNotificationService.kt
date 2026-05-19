package com.ournight.api_server.domain.notification.service

import com.ournight.api_server.domain.notification.PosStreamKey
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Range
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
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

@Service
class SseNotificationService(
    private val redisTemplate: StringRedisTemplate,
    private val streamContainer: StreamMessageListenerContainer<String, MapRecord<String, String, String>>,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    private fun channelKey(storeId: String): String = storeId
    private fun streamKey(storeId: String): String = PosStreamKey.store(storeId)
    private data class SseMsg(val name: String, val data: String, val id: String)
    private val knownEventNames = setOf(
        "RELOAD_REQUIRED",
        "HALL_PAYMENT",
        "HALL_PAYMENT_RESOLVED",
        "HALL_PAYMENT_CANCELED",
        "HALL_SERVE",
        "HALL_SERVE_RESOLVED",
        "CUSTOMER_CALL",
        "CUSTOMER_CALL_RESOLVED",
        "KITCHEN_COOK",
        "KITCHEN_COOK_RESOLVED",
        "HALL_ORDER_ITEM_DECREASED",
        "KITCHEN_ORDER_ITEM_DECREASED",
        "HALL_ORDER_ITEM_CANCELED",
        "KITCHEN_ORDER_ITEM_CANCELED",
        "TABLE_SUMMARY_CHANGED",
        "ORDERS_REASSIGNED_TO_SESSION",
        "KITCHEN_MENU_CHANGED",
    )

    private val emitters = ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>>()
    private val subscriptions = ConcurrentHashMap<String, Subscription>()
    private val queues = ConcurrentHashMap<String, ArrayBlockingQueue<SseMsg>>()
    private fun queueOf(chanKey: String) = queues.computeIfAbsent(chanKey) { ArrayBlockingQueue(2000) }

    private val replayQueues = ConcurrentHashMap<SseEmitter, ArrayBlockingQueue<SseMsg>>()
    private fun replayQueueOf(emitter: SseEmitter) =
        replayQueues.computeIfAbsent(emitter) { ArrayBlockingQueue(500) }
    private val connectionIds = ConcurrentHashMap<SseEmitter, String>()

    private val senderWorkers = 16
    private val senderExec = Executors.newFixedThreadPool(senderWorkers)
    private fun shard(chanKey: String) = (chanKey.hashCode() and Int.MAX_VALUE) % senderWorkers
    private val activeFlag = ConcurrentHashMap<String, Boolean>()
    private val activeKeys = Array(senderWorkers) { ConcurrentLinkedQueue<String>() }

    fun createTicket(storeId: UUID): String {
        val ticket = UUID.randomUUID().toString().replace("-", "")
        redisTemplate.opsForValue().set("ticket:$ticket", storeId.toString(), Duration.ofSeconds(30))
        return ticket
    }

    fun subscribe(
        expectedStoreId: UUID,
        ticket: String,
        connectionId: String?,
        lastEventId: String?
    ): SseEmitter {
        val storeIdStr = redisTemplate.opsForValue().getAndDelete("ticket:$ticket")
            ?: throw BusinessException(ErrorCode.INVALID_TICKET)

        if (storeIdStr != expectedStoreId.toString()) {
            throw BusinessException(ErrorCode.INVALID_TICKET)
        }

        val emitter = SseEmitter(60 * 60 * 1000L)
        val chanKey = channelKey(storeIdStr)
        val sKey = streamKey(storeIdStr)
        val safeConnectionId = connectionId?.takeIf { it.isNotBlank() }?.take(128) ?: UUID.randomUUID().toString()

        registerEmitter(chanKey, emitter, sKey, safeConnectionId)
        markActive(chanKey)
        logger.info("[SSE-CONNECT] storeId={} connectionId={} lastEventId={}", storeIdStr, safeConnectionId, lastEventId)

        sendToEmitter(emitter, "connect", "connected", "0-0")

        if (!lastEventId.isNullOrBlank()) {
            replayMissingEvents(sKey, lastEventId, emitter)
            markActive(chanKey)
        }

        return emitter
    }

    @Scheduled(fixedRate = 20000)
    fun sendHeartbeat() {
        emitters.keys.forEach { chanKey ->
            enqueue(chanKey, SseMsg("PING", "{}", "0-0"))
        }
    }

    private fun startRedisSubscription(chanKey: String, streamKey: String) {
        subscriptions.compute(chanKey) { _, existing ->
            if (existing != null) return@compute existing

            val listener = StreamListener<String, MapRecord<String, String, String>> { message ->
                try {
                    val type = message.value["type"] ?: "UNKNOWN"
                    val payload = message.value["payload"] ?: "{}"
                    val id = message.id.toString()
                    if (type !in knownEventNames) {
                        logger.warn("Unknown SSE event type: type={} id={} streamKey={}", type, id, streamKey)
                        enqueue(chanKey, SseMsg("RELOAD_REQUIRED", "{}", id))
                        return@StreamListener
                    }

                    enqueue(chanKey, SseMsg(type, payload, id))
                } catch (e: Exception) {
                    logger.error("Error processing redis message", e)
                }
            }

            try {
                val subscription = streamContainer.receive(
                    StreamOffset.create(streamKey, ReadOffset.latest()),
                    listener
                )
                logger.info("Redis Subscription Started: chanKey=$chanKey")
                subscription
            } catch (e: Exception) {
                logger.error("Failed to start redis subscription", e)
                null
            }
        }
    }

    @PostConstruct
    fun init() {
        streamContainer.start()
        startSenders()
    }

    private fun startSenders() {
        repeat(senderWorkers) { idx ->
            senderExec.submit {
                val myKeys = mutableListOf<String>()

                while (!Thread.currentThread().isInterrupted) {
                    while (true) {
                        val k = activeKeys[idx].poll() ?: break
                        myKeys.add(k)
                    }

                    val it = myKeys.listIterator()
                    while (it.hasNext()) {
                        val chanKey = it.next()
                        val q = queues[chanKey]
                        if (q == null) {
                            activeFlag.remove(chanKey)
                            it.remove()
                            continue
                        }

                        drainReplay(chanKey, limitPerEmitter = 20)

                        var processed = 0
                        while (processed < 50) {
                            val msg = q.poll() ?: break
                            broadcastNow(chanKey, msg)
                            processed++
                        }

                        if (q.isEmpty() && !hasReplay(chanKey)) {
                            activeFlag.remove(chanKey)
                            it.remove()
                        }
                    }

                    Thread.sleep(2)
                }
            }
        }
    }

    private fun markActive(chanKey: String) {
        if (activeFlag.putIfAbsent(chanKey, true) == null) {
            activeKeys[shard(chanKey)].offer(chanKey)
        }
    }

    private fun enqueue(chanKey: String, msg: SseMsg) {
        val q = queueOf(chanKey)
        if (q.offer(msg)) {
            markActive(chanKey)
            return
        }
        logger.warn("queue overflow: chanKey=$chanKey")
        q.clear()
        q.offer(SseMsg("RELOAD_REQUIRED", "{}", "0-0"))
        markActive(chanKey)
    }

    private fun hasReplay(chanKey: String): Boolean {
        val list = emitters[chanKey] ?: return false
        return list.any { emitter -> replayQueues[emitter]?.isEmpty() == false }
    }

    private fun broadcastNow(chanKey: String, msg: SseMsg) {
        emitters[chanKey]?.forEach { emitter ->
            sendToEmitter(emitter, msg.name, msg.data, msg.id)
        }
    }

    private fun enqueueReplay(emitter: SseEmitter, msg: SseMsg) {
        val q = replayQueueOf(emitter)
        if (!q.offer(msg)) {
            q.clear()
            q.offer(SseMsg("RELOAD_REQUIRED", "{}", "0-0"))
        }
    }

    private fun drainReplay(chanKey: String, limitPerEmitter: Int = 20) {
        val list = emitters[chanKey] ?: return
        for (emitter in list) {
            val q = replayQueues[emitter] ?: continue
            var n = 0
            while (n++ < limitPerEmitter) {
                val msg = q.poll() ?: break
                sendToEmitter(emitter, msg.name, msg.data, msg.id)
            }
        }
    }

    private fun registerEmitter(chanKey: String, emitter: SseEmitter, streamKey: String, connectionId: String) {
        connectionIds[emitter] = connectionId
        emitter.onCompletion { unregisterEmitter(chanKey, emitter, "completion") }
        emitter.onTimeout { emitter.complete(); unregisterEmitter(chanKey, emitter, "timeout") }
        emitter.onError {
            logger.warn("[SSE-ERROR] storeId={} connectionId={}", chanKey, connectionId)
            unregisterEmitter(chanKey, emitter, "error")
        }

        emitters.compute(chanKey) { _, list ->
            val newList = list ?: CopyOnWriteArrayList()
            newList.add(emitter)
            newList
        }

        startRedisSubscription(chanKey, streamKey)
    }

    private fun unregisterEmitter(chanKey: String, emitter: SseEmitter, reason: String) {
        val connectionId = connectionIds.remove(emitter)
        replayQueues.remove(emitter)?.clear()
        logger.info("[SSE-DISCONNECT] storeId={} connectionId={} reason={}", chanKey, connectionId, reason)

        emitters.computeIfPresent(chanKey) { _, list ->
            list.remove(emitter)
            if (list.isEmpty()) {
                cancelSubscription(chanKey)
                queues.remove(chanKey)?.clear()
                activeFlag.remove(chanKey)
                null
            } else {
                list
            }
        }
    }

    private fun cancelSubscription(chanKey: String) {
        subscriptions.computeIfPresent(chanKey) { _, sub ->
            try {
                sub.cancel()
                logger.info("Redis Subscription Cancelled: chanKey=$chanKey")
            } catch (e: Exception) {
                logger.warn("Cancel failed: chanKey=$chanKey", e)
            }
            null
        }
    }

    private fun replayMissingEvents(streamKey: String, lastEventId: String, emitter: SseEmitter) {
        try {
            if (isReplayGapExpired(streamKey, lastEventId)) {
                logger.warn("Replay gap expired for $streamKey. lastEventId=$lastEventId. Requesting Reload.")
                sendReloadSignal(emitter)
                return
            }

            val range = Range.rightOpen(lastEventId, "+")
            val events = redisTemplate.opsForStream<String, String>().range(streamKey, range) ?: return
            var count = 0
            for (record in events) {
                if (count++ >= 300) {
                    enqueueReplay(emitter, SseMsg("RELOAD_REQUIRED", "{}", "0-0"))
                    return
                }
                val data = record.value
                val type = data["type"] ?: "UNKNOWN"
                if (type !in knownEventNames) {
                    enqueueReplay(emitter, SseMsg("RELOAD_REQUIRED", "{}", record.id.toString()))
                    return
                }

                enqueueReplay(
                    emitter,
                    SseMsg(
                        type,
                        data["payload"] ?: "{}",
                        record.id.toString()
                    )
                )
            }
        } catch (e: Exception) {
            logger.warn("Replay failed for $streamKey ID: $lastEventId. Requesting Reload.")
            sendReloadSignal(emitter)
        }
    }

    private fun isReplayGapExpired(streamKey: String, lastEventId: String): Boolean {
        val lastId = parseStreamId(lastEventId) ?: return true
        val info = try {
            redisTemplate.opsForStream<String, String>().info(streamKey)
        } catch (_: Exception) {
            return false
        }
        val firstId = info.firstEntryId() ?: return false
        return compareStreamIds(parseStreamId(firstId) ?: return false, lastId) > 0
    }

    private fun parseStreamId(id: String): Pair<Long, Long>? {
        val parts = id.split("-", limit = 2)
        if (parts.size != 2) return null
        val millisecondsTime = parts[0].toLongOrNull() ?: return null
        val sequence = parts[1].toLongOrNull() ?: return null
        return millisecondsTime to sequence
    }

    private fun compareStreamIds(a: Pair<Long, Long>, b: Pair<Long, Long>): Int {
        val timeCompare = a.first.compareTo(b.first)
        if (timeCompare != 0) return timeCompare
        return a.second.compareTo(b.second)
    }

    private fun sendReloadSignal(emitter: SseEmitter) {
        sendToEmitter(emitter, "RELOAD_REQUIRED", "{}", "0-0")
    }

    private fun sendToEmitter(emitter: SseEmitter, name: String, data: String, id: String) {
        try {
            emitter.send(
                SseEmitter.event()
                    .id(id)
                    .name(name)
                    .data(data)
                    .reconnectTime(2000)
            )
        } catch (e: Exception) {
            logger.debug("Failed to send SSE event: ${e.message}")
            emitter.completeWithError(e)
        }
    }
}
