package com.ournight.api_server.global.jwt

import com.ournight.api_server.domain.user.model.CustomUserDetails
import com.ournight.api_server.domain.user.repository.UserRepository
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.data.repository.findByIdOrNull
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

@Component
@Profile("dev") // 개발 환경에서만 동작하도록 설정
class MockAuthFilter(
    private val userRepository: UserRepository // 실제 DB에서 유저를 조회하거나 Mocking
) : OncePerRequestFilter() {


    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, filterChain: FilterChain) {
        val testUserId = request.getHeader("X-Test-User-Id")
            ?: request.getParameter("testUserId")
        println("🔍 요청 들어온 ID: $testUserId")

        if (testUserId != null) {
            // 1. DB에서 유저 조회 (또는 가짜 유저 생성)
            val user = userRepository.findByIdOrNull(UUID.fromString(testUserId))
                ?: throw IllegalArgumentException("테스트 유저가 없습니다.")

            val userDetails = CustomUserDetails(user)
            val auth = UsernamePasswordAuthenticationToken(
                userDetails,
                null,
                userDetails.authorities
            )

            SecurityContextHolder.getContext().authentication = auth
        }

        filterChain.doFilter(request, response)
    }
}