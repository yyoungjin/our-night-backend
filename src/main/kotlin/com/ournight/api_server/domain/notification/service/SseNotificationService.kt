package com.ournight.api_server.domain.notification.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.domain.notification.PosStreamKey
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Range
import org.springframework.data.redis.connection.stream.MapRecord
import org.springframework.data.redis.connection.stream.ReadOffset
import org.springframework.data.redis.connection.stream.StreamReadOptions
import org.springframework.data.redis.connection.stream.StreamOffset
import org.springframework.data.redis.core.StringRedisTemplate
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
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

@Service
class SseNotificationService(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper,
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
    private val streamReaders = ConcurrentHashMap<String, Future<*>>()
    private val queues = ConcurrentHashMap<String, ArrayBlockingQueue<SseMsg>>()
    private fun queueOf(chanKey: String) = queues.computeIfAbsent(chanKey) { ArrayBlockingQueue(2000) }

    private val replayQueues = ConcurrentHashMap<SseEmitter, ArrayBlockingQueue<SseMsg>>()
    private fun replayQueueOf(emitter: SseEmitter) =
        replayQueues.computeIfAbsent(emitter) { ArrayBlockingQueue(500) }
    private val outboundQueues = ConcurrentHashMap<SseEmitter, ArrayBlockingQueue<SseMsg>>()
    private fun outboundQueueOf(emitter: SseEmitter) =
        outboundQueues.computeIfAbsent(emitter) { ArrayBlockingQueue(500) }
    private val connectionIds = ConcurrentHashMap<SseEmitter, String>()

    private val senderWorkers = 16
    private val senderExec = Executors.newFixedThreadPool(senderWorkers)
    private val emitterSenderExec = Executors.newCachedThreadPool()
    private val streamReaderExec = Executors.newCachedThreadPool()
    private val emitterSenderTasks = ConcurrentHashMap<SseEmitter, Future<*>>()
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

        enqueueOutbound(chanKey, emitter, SseMsg("connect", "connected", "0-0"))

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

    private fun startRedisReader(chanKey: String, streamKey: String) {
        streamReaders.compute(chanKey) { _, existing ->
            if (existing != null) return@compute existing

            try {
                val startId = currentStreamTailId(streamKey)
                val task = streamReaderExec.submit { readStreamLoop(chanKey, streamKey, startId) }
                logger.info("Redis Stream Reader Started: chanKey={} streamKey={} startId={}", chanKey, streamKey, startId)
                task
            } catch (e: Exception) {
                logger.error("Failed to start redis stream reader", e)
                null
            }
        }
    }

    @PostConstruct
    fun init() {
        startSenders()
    }

    @PreDestroy
    fun shutdown() {
        logger.info("[SSE-SHUTDOWN] notifying active emitters before service stop")
        emitters.forEach { (chanKey, list) ->
            list.forEach { emitter ->
                sendToEmitter(emitter, "RELOAD_REQUIRED", "{}", "0-0")
                emitter.complete()
                unregisterEmitter(chanKey, emitter, "shutdown")
            }
        }
        streamReaders.values.forEach { it.cancel(true) }
        emitterSenderTasks.values.forEach { it.cancel(true) }
        streamReaderExec.shutdownNow()
        emitterSenderExec.shutdownNow()
        senderExec.shutdownNow()
    }

    private fun readStreamLoop(chanKey: String, streamKey: String, initialLastSeenId: String) {
        var lastSeenId = initialLastSeenId
        val options = StreamReadOptions.empty()
            .count(100)
            .block(Duration.ofSeconds(2))

        while (!Thread.currentThread().isInterrupted && emitters.containsKey(chanKey)) {
            try {
                val records = redisTemplate.opsForStream<String, String>().read(
                    options,
                    StreamOffset.create(streamKey, ReadOffset.from(lastSeenId))
                ) ?: emptyList()

                for (record in records) {
                    lastSeenId = record.id.toString()
                    enqueueRecord(chanKey, streamKey, record)
                }
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                logger.warn("Redis stream read failed: chanKey={} streamKey={} lastSeenId={}", chanKey, streamKey, lastSeenId)
                enqueue(chanKey, SseMsg("RELOAD_REQUIRED", "{}", "0-0"))
                Thread.sleep(1000)
            }
        }

        logger.info("Redis Stream Reader Stopped: chanKey={} streamKey={} lastSeenId={}", chanKey, streamKey, lastSeenId)
    }

    private fun enqueueRecord(chanKey: String, streamKey: String, message: MapRecord<String, String, String>) {
        try {
            val type = message.value["type"] ?: "UNKNOWN"
            val payload = message.value["payload"] ?: "{}"
            val id = message.id.toString()
            if (type !in knownEventNames) {
                logger.warn("Unknown SSE event type: type={} id={} streamKey={}", type, id, streamKey)
                enqueue(chanKey, SseMsg("RELOAD_REQUIRED", "{}", id))
                return
            }

            enqueue(chanKey, SseMsg(type, payloadWithOutboxEventId(payload, message.value["eventId"]), id))
        } catch (e: Exception) {
            logger.error("Error processing redis message", e)
        }
    }

    private fun payloadWithOutboxEventId(payload: String, outboxEventId: String?): String {
        if (outboxEventId.isNullOrBlank()) return payload

        return try {
            val node = objectMapper.readTree(payload)
            if (!node.isObject) return payload

            (node as com.fasterxml.jackson.databind.node.ObjectNode)
                .put("__outboxEventId", outboxEventId)
            objectMapper.writeValueAsString(node)
        } catch (_: Exception) {
            payload
        }
    }

    private fun currentStreamTailId(streamKey: String): String =
        try {
            val info = redisTemplate.opsForStream<String, String>().info(streamKey)
            info.lastGeneratedId() ?: info.lastEntryId() ?: "0-0"
        } catch (_: Exception) {
            "0-0"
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
            enqueueOutbound(chanKey, emitter, msg)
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
                enqueueOutbound(chanKey, emitter, msg)
            }
        }
    }

    private fun registerEmitter(chanKey: String, emitter: SseEmitter, streamKey: String, connectionId: String) {
        connectionIds[emitter] = connectionId
        outboundQueueOf(emitter)
        startEmitterSender(chanKey, emitter, connectionId)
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

        startRedisReader(chanKey, streamKey)
    }

    private fun startEmitterSender(chanKey: String, emitter: SseEmitter, connectionId: String) {
        val task = emitterSenderExec.submit {
            while (!Thread.currentThread().isInterrupted && outboundQueues.containsKey(emitter)) {
                val msg = try {
                    outboundQueues[emitter]?.poll(30, TimeUnit.SECONDS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    null
                } ?: continue

                if (!sendToEmitter(emitter, msg.name, msg.data, msg.id)) {
                    unregisterEmitter(chanKey, emitter, "send-failed")
                    break
                }
            }
            logger.info("[SSE-SENDER-STOP] storeId={} connectionId={}", chanKey, connectionId)
        }
        emitterSenderTasks[emitter] = task
    }

    private fun enqueueOutbound(chanKey: String, emitter: SseEmitter, msg: SseMsg) {
        val q = outboundQueues[emitter] ?: return
        if (q.offer(msg)) return

        logger.warn("[SSE-SLOW-CONSUMER] storeId={} connectionId={} outbound queue overflow", chanKey, connectionIds[emitter])
        q.clear()
        q.offer(SseMsg("RELOAD_REQUIRED", "{}", "0-0"))
        emitter.complete()
        unregisterEmitter(chanKey, emitter, "slow-consumer")
    }

    private fun unregisterEmitter(chanKey: String, emitter: SseEmitter, reason: String) {
        val connectionId = connectionIds.remove(emitter)
        replayQueues.remove(emitter)?.clear()
        outboundQueues.remove(emitter)?.clear()
        emitterSenderTasks.remove(emitter)?.cancel(true)
        logger.info("[SSE-DISCONNECT] storeId={} connectionId={} reason={}", chanKey, connectionId, reason)

        emitters.computeIfPresent(chanKey) { _, list ->
            list.remove(emitter)
            if (list.isEmpty()) {
                cancelStreamReader(chanKey)
                queues.remove(chanKey)?.clear()
                activeFlag.remove(chanKey)
                null
            } else {
                list
            }
        }
    }

    private fun cancelStreamReader(chanKey: String) {
        streamReaders.computeIfPresent(chanKey) { _, task ->
            try {
                task.cancel(true)
                logger.info("Redis Stream Reader Cancelled: chanKey={}", chanKey)
            } catch (e: Exception) {
                logger.warn("Cancel failed: chanKey={}", chanKey, e)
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
                        payloadWithOutboxEventId(data["payload"] ?: "{}", data["eventId"]),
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

    private fun sendToEmitter(emitter: SseEmitter, name: String, data: String, id: String): Boolean {
        try {
            emitter.send(
                SseEmitter.event()
                    .id(id)
                    .name(name)
                    .data(data)
                    .reconnectTime(2000)
            )
            return true
        } catch (e: Exception) {
            logger.debug("Failed to send SSE event: ${e.message}")
            emitter.completeWithError(e)
            return false
        }
    }
}
