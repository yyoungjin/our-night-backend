package com.ournight.api_server.domain.auth.service

import com.ournight.api_server.common.jwt.JwtTokenProvider
import com.ournight.api_server.domain.auth.dto.AuthDtos
import com.ournight.api_server.domain.auth.model.RefreshToken
import com.ournight.api_server.domain.auth.repository.RefreshTokenRepository
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.infra.kakao.KakaoApiClient
import com.ournight.api_server.infra.kakao.KakaoAuthClient
import jakarta.transaction.Transactional
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

@Service
class AuthService (
    private val kakaoAuthClient: KakaoAuthClient,
    private val kakaoApiClient: KakaoApiClient,
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val jwtTokenProvider: JwtTokenProvider,

    @Value("\${kakao.client-id}") private val clientId: String,
    @Value("\${kakao.redirect-uri}") private val redirectUri: String,
    @Value("\${kakao.client-secret}") private val clientSecret: String
) {
    @Transactional
    fun login(authCode: String): AuthDtos.LoginResponse {
        val kakaoToken = kakaoAuthClient.getAccessToken(
            clientId = clientId,
            redirectUri = redirectUri,
            code = authCode,
            clientSecret = clientSecret
        )

        val kakaoUser = kakaoApiClient.getUserInfo("Bearer ${kakaoToken.accessToken}")
        val user = userRepository.findByKakaoId(kakaoUser.id) ?: userRepository.save(
            User(
                kakaoId = kakaoUser.id,
                nickname = kakaoUser.properties.nickname
            )
        )

        val accessToken = jwtTokenProvider.createAccessToken(user.id!!, user.role)
        val refreshToken = jwtTokenProvider.createRefreshToken(user.id!!)

        refreshTokenRepository.save(RefreshToken(user.id.toString(), refreshToken))

        return AuthDtos.LoginResponse(
            accessToken = accessToken,
            refreshToken = refreshToken
        )
    }
}