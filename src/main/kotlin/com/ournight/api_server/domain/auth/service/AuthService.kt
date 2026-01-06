package com.ournight.api_server.domain.auth.service

import com.ournight.api_server.global.jwt.JwtTokenProvider
import com.ournight.api_server.domain.auth.dto.AuthDtos
import com.ournight.api_server.domain.auth.model.RefreshToken
import com.ournight.api_server.domain.auth.repository.RefreshTokenRepository
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.infra.kakao.KakaoApiClient
import com.ournight.api_server.infra.kakao.KakaoAuthClient
import io.jsonwebtoken.ExpiredJwtException
import jakarta.servlet.http.HttpServletRequest
import jakarta.transaction.Transactional
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.util.UUID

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
            refreshToken = refreshToken,
            userId = user.id,
            nickname = user.nickname
        )
    }

    @Transactional
    fun reissue(refreshToken: String): AuthDtos.TokenResponse {
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw IllegalArgumentException("Invalid refresh token")
        }
        val userId: UUID = jwtTokenProvider.getUserIdFromToken(refreshToken)

        val savedToken = refreshTokenRepository.findById(userId.toString())
            .orElseThrow { IllegalArgumentException("Refresh token not found") }
        if (savedToken.token != refreshToken) {
            throw IllegalArgumentException("Token mismatch")
        }
        val user = userRepository.findById(userId).orElseThrow { IllegalArgumentException("User not found") }

        val newAccessToken = jwtTokenProvider.createAccessToken(user.id!!, user.role)
        val newRefreshToken = jwtTokenProvider.createRefreshToken(user.id!!)
        refreshTokenRepository.save(
            RefreshToken(userId.toString(), newRefreshToken)
        )

        return AuthDtos.TokenResponse(
            accessToken = newAccessToken,
            refreshToken = newRefreshToken
        )
    }

    @Transactional
    fun kakaoLogout(bearerToken: String, requestRefreshToken: String) {
        val accessToken = jwtTokenProvider.resolveToken(bearerToken)

        val userId = try {
            jwtTokenProvider.getUserIdFromToken(accessToken)
        } catch (e: ExpiredJwtException) {
            UUID.fromString(e.claims.subject)
        } catch (e: Exception) {
            throw IllegalArgumentException("유효하지 않은 Access Token입니다.")
        }

        val savedToken = refreshTokenRepository.findById(userId.toString()).orElse(null)
        if (savedToken != null && savedToken.token == requestRefreshToken) {
            refreshTokenRepository.deleteById(userId.toString())
        } else {
            println("WARN: 로그아웃 요청 토큰 불일치 또는 이미 삭제됨 - User: $userId")
        }
    }
}