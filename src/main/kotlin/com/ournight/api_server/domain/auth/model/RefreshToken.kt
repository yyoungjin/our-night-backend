package com.ournight.api_server.domain.auth.model

import org.springframework.data.annotation.Id
import org.springframework.data.redis.core.RedisHash

@RedisHash(value = "refreshToken", timeToLive = 60 * 60 * 24 * 7)
data class RefreshToken(
    @Id
    val userId: String, // Redis Key로 사용됨

    val token: String   // 실제 Refresh Token 값
)