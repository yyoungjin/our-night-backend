package com.ournight.api_server.infra.redis

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.api.customer.dto.CartDto
import com.ournight.api_server.domain.notification.event.CartUpdateEvent
import org.springframework.data.redis.connection.Message
import org.springframework.data.redis.connection.MessageListener
import org.springframework.messaging.simp.SimpMessagingTemplate
import org.springframework.stereotype.Component
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@Component
class CartRedisSubscriber(
    private val objectMapper: ObjectMapper,
    private val messagingTemplate: SimpMessagingTemplate
) : MessageListener {
    private val log: Logger = LoggerFactory.getLogger(CartRedisSubscriber::class.java)

    override fun onMessage(message: Message, pattern: ByteArray?) {
        try {
            // 1. Redis에서 온 메시지(JSON String) 읽기
            val bodyJson = String(message.body)

            // 2. DTO로 변환
            val event = objectMapper.readValue(bodyJson, CartUpdateEvent::class.java)

            // 3. 해당 테이블을 구독 중인 WebSocket 클라이언트들에게만 전송
            val cartDto = event.payload

            // Destination 생성
            val destination = "/sub/tables/${event.tableId}/cart"

            messagingTemplate.convertAndSend(destination, cartDto)

            log.info("Redis -> WebSocket Broadcast to $destination")

        } catch (e: Exception) {
            log.error("Redis 메시지 처리 실패: ${String(message.body)}", e)
        }
    }
}