package com.ournight.api_server.infra.redis

import com.fasterxml.jackson.databind.ObjectMapper
import com.ournight.api_server.api.client.dto.CartDto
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
            val bodyJson = String(message.body)

            val cartDto = objectMapper.readValue(bodyJson, CartDto::class.java)

            val destination = "/sub/tables/${cartDto.tableId}/cart"

            messagingTemplate.convertAndSend(destination, cartDto)

        } catch (e: Exception) {
            log.error("Failed to handle Redis message: ${String(message.body)}", e)
        }
    }
}