package com.ournight.api_server.global.config
import org.springframework.context.annotation.Configuration
import org.springframework.messaging.simp.config.MessageBrokerRegistry
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker
import org.springframework.web.socket.config.annotation.StompEndpointRegistry
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer

@Configuration
@EnableWebSocketMessageBroker
class WebSocketConfig: WebSocketMessageBrokerConfigurer {

    override fun configureMessageBroker(config: MessageBrokerRegistry) {
        // 1. 구독(Subscribe) 경로 설정
        config.enableSimpleBroker("/sub", "/topic")

        // 2. 발행(Publish) 경로 설정 (클라이언트 -> 서버)
        config.setApplicationDestinationPrefixes("/pub")
    }

    override fun registerStompEndpoints(registry: StompEndpointRegistry) {
        // 3. 소켓 연결 엔드포인트
        // ws://domain/ws-stomp 로 연결 시도
        registry.addEndpoint("/ws-stomp")
            .setAllowedOriginPatterns("*") // TODO: CORS 허용 (실제 운영 시 프론트 도메인으로 제한
            .withSockJS()
    }
}