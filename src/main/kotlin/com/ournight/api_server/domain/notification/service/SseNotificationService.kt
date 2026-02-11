package com.ournight.api_server.domain.notification.service

import com.ournight.api_server.domain.notification.PosRole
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

    private fun channelKey(storeId: String, role: PosRole): String = "$storeId:${role.name}"
    private fun streamKey(storeId: String, role: PosRole): String = PosRole.streamKey(storeId, role)
    private data class SseMsg(val name: String, val data: String, val id: String)

    // state1. emitters
    private val emitters = ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>>()

    // state2 subscriptions
    private val subscriptions = ConcurrentHashMap<String, Subscription>()

    // state3. queues
    private val queues = ConcurrentHashMap<String, ArrayBlockingQueue<SseMsg>>()
    private fun queueOf(chanKey: String) =
        queues.computeIfAbsent(chanKey) { ArrayBlockingQueue(2000) } // burst 대비, 조절

    // state4. replayQueues
    private val replayQueues = ConcurrentHashMap<SseEmitter, ArrayBlockingQueue<SseMsg>>()
    private fun replayQueueOf(emitter: SseEmitter) =
        replayQueues.computeIfAbsent(emitter) { ArrayBlockingQueue(500) } // cap

    // state5. activeFlag & activeKeys
    private val senderWorkers = 16
    private val senderExec = Executors.newFixedThreadPool(senderWorkers)
    private fun shard(chanKey: String) = (chanKey.hashCode() and Int.MAX_VALUE) % senderWorkers
    private val activeFlag = ConcurrentHashMap<String, Boolean>()
    private val activeKeys = Array(senderWorkers) { ConcurrentLinkedQueue<String>() }

    // flow-entry1
    // 보안을 위해 특정 매장 ID와 매핑된 10초 유효기간의 일회성 인증 티켓 발급
    fun createTicket(storeId: UUID): String {
        val ticket = UUID.randomUUID().toString().replace("-", "")
        redisTemplate.opsForValue().set("ticket:$ticket", storeId.toString(), Duration.ofSeconds(10)) // 10초 후 자동 만료 (Short-lived)
        return ticket
    }

    // flow-Entry2
    // 티켓을 검증하여 클라이언트와 SSE 연결을 맺고, 끊겼던 시간 동안의 누락된 이벤트를 복구하여 전송
    fun subscribe(ticket: String, roleRaw: String, lastEventId: String?): SseEmitter {
        // 1. Ticket 검증 (One-time Use)
        val storeIdStr = redisTemplate.opsForValue().getAndDelete("ticket:$ticket")
            ?: throw BusinessException(ErrorCode.INVALID_TICKET)
        val role = runCatching { PosRole.valueOf(roleRaw.trim().uppercase()) }
            .getOrElse { throw BusinessException(ErrorCode.INVALID_ROLE) }

        val emitter = SseEmitter(60 * 60 * 1000L) // 1시간 Timeout TODO: Nginx 설정과 맞춰야 함
        val chanKey = channelKey(storeIdStr, role)
        val sKey = streamKey(storeIdStr, role)

        // 3. Emitter 등록 & Redis 리스닝 시작
        registerEmitter(chanKey, emitter, sKey)

        markActive(chanKey)

        // 4. Initial connection check (더미 데이터)
        sendToEmitter(emitter, "connect", "connected", "0-0")

        // 5. Replay Logic (네트워크 끊김 복구)
        if (!lastEventId.isNullOrBlank()) {
            replayMissingEvents(sKey, lastEventId, emitter)
        }

        return emitter
    }

    // flow-entry3
    // 20초마다 더미 데이터(ping)를 전송하여 네트워크 idle 상태로 인한 연결 끊김을 방지
    @Scheduled(fixedRate = 20000)
    fun sendHeartbeat() {
        emitters.keys.forEach { chanKey ->
            enqueue(chanKey, SseMsg("PING", "{}", "0-0"))
        }
    }

    // flow-entry4 (redis event flow)
    // Redis Stream의 특정 토픽을 실시간으로 감시하며 새로운 메시지가 도착하면 즉시 브로드캐스팅 로직을 실행
    private fun startRedisSubscription(chanKey: String, streamKey: String) {
        subscriptions.compute(chanKey) { _, existing ->
            if (existing != null) return@compute existing
            val listener = StreamListener<String, MapRecord<String, String, String>> { message ->
                try {
                    val type = message.value["type"] ?: "UNKNOWN"
                    val payload = message.value["payload"] ?: "{}"
                    val id = message.id.toString()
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
                    // 신규 active key 수집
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
                        while (processed < 50) { // 한 chanKey가 sender를 독점하지 않게 cap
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
        // overflow policy: drop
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
        emitters[chanKey] ?.forEach { emitter ->
            sendToEmitter(emitter, msg.name, msg.data, msg.id)
        }
    }

    private fun enqueueReplay(emitter: SseEmitter, msg: SseMsg) {
        val q = replayQueueOf(emitter)
        if (!q.offer(msg)) {
            // replay가 너무 많으면 화면 reload로 degrade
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

    // 생성된 SSE 연결 객체를 메모리에 등록하고, 해당 매장에 대한 Redis 구독이 없다면 새롭게 시작
    private fun registerEmitter(chanKey: String, emitter: SseEmitter, streamKey: String) {
        // 콜백 설정 (완료/타임아웃/에러 시 제거)
        emitter.onCompletion { unregisterEmitter(chanKey, emitter) }
        emitter.onTimeout { emitter.complete(); unregisterEmitter(chanKey, emitter) }
        emitter.onError { unregisterEmitter(chanKey, emitter) }

        // compute 로직을 사용하여 원자성 보장
        emitters.compute(chanKey) { _, list ->
            val newList = list ?: CopyOnWriteArrayList()
            newList.add(emitter)
            newList

        }

        // 구독이 없으면 시작
        startRedisSubscription(chanKey, streamKey)
    }

    // 연결이 종료된 객체를 메모리에서 제거하며, 더 이상 연결된 클라이언트가 없으면 Redis 구독도 해제하여 자원을 반납
    private fun unregisterEmitter(chanKey: String, emitter: SseEmitter) {

        replayQueues.remove(emitter)?.clear()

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

    // 클라이언트가 마지막으로 받은 ID 이후의 이벤트를 Redis Stream에서 조회하여 유실 없이 재전송
    private fun replayMissingEvents(streamKey: String, lastEventId: String, emitter: SseEmitter) {
        try {
            val range = Range.rightOpen(lastEventId, "+")
            val events = redisTemplate.opsForStream<String, String>().range(streamKey, range) ?: return
            var count = 0
            for (record in events) {
                if (count++ >= 300) { // cap
                    enqueueReplay(emitter, SseMsg("RELOAD_REQUIRED", "{}", "0-0"))
                    return
                }
                val data = record.value
                enqueueReplay(
                    emitter,
                    SseMsg(
                        data["type"] ?: "UNKNOWN",
                        data["payload"] ?: "{}",
                        record.id.toString()
                    )
                )
            }
        } catch (e: Exception) { // ID가 너무 오래되어 삭제된 경우 등
            logger.warn("Replay failed for $streamKey ID: $lastEventId. Requesting Reload.")
            checkIfExpiredAndReload(streamKey, lastEventId, emitter)
        }
    }

    // 클라이언트가 요청한 마지막 이벤트가 Redis 보관 기간을 지나 삭제된 경우, 데이터 정합성을 위해 화면 새로고침 신호를 보냄
    private fun checkIfExpiredAndReload(streamKey: String, lastEventId: String, emitter: SseEmitter) {
        // 현재 Stream의 가장 오래된 ID 조회
        val info = redisTemplate.opsForStream<String, String>().info(streamKey)
        val firstId = info.firstEntryId()

        // lastEventId < firstId 인지 비교
        if (firstId != null && isFirstIdGrandThanLastId(firstId, lastEventId)) {
            sendReloadSignal(emitter)
        }
    }

    private fun isFirstIdGrandThanLastId(firstId: String, lastId: String): Boolean {
        val firstTs = firstId.split("-")[0].toLong()
        val lastTs = lastId.split("-")[0].toLong()
        return firstTs > lastTs
    }

    private fun sendReloadSignal(emitter: SseEmitter) {
        sendToEmitter(emitter, "RELOAD_REQUIRED", "{}", "0-0")
    }


    // 개별 클라이언트에게 SSE 프로토콜 형식에 맞춰 실제 데이터를 네트워크로 출력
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


}