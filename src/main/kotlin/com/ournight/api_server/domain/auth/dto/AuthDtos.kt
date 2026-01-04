package com.ournight.api_server.domain.auth.dto

class AuthDtos {
    data class KakaoLoginRequest(
        val code: String
    )

    data class LoginResponse(
        val accessToken: String,
        val refreshToken: String,
        val userId: Long? = null,
        val nickname: String? = null
    )
}