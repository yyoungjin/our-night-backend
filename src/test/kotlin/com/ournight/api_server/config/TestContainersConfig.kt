//package com.ournight.api_server.config
//
//import com.ournight.api_server.domain.user.model.User
//import com.ournight.api_server.domain.user.model.UserRole
//import jakarta.servlet.FilterChain
//import jakarta.servlet.http.HttpServletRequest
//import jakarta.servlet.http.HttpServletResponse
//import org.springframework.context.annotation.Bean
//import org.springframework.context.annotation.Configuration
//import org.springframework.context.annotation.Profile
//import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
//import org.springframework.security.config.annotation.web.builders.HttpSecurity
//import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
//import org.springframework.security.core.authority.SimpleGrantedAuthority
//import org.springframework.security.core.context.SecurityContextHolder
//import org.springframework.security.web.SecurityFilterChain
//import org.springframework.security.web.authentication.www.BasicAuthenticationFilter
//import org.springframework.web.filter.OncePerRequestFilter
//import java.util.*
//
//@Configuration
//@EnableWebSecurity
//@Profile("stress") // 프로필 확인 필수!
//class TestContainersConfig {
//
//	@Bean
//	fun filterChain(http: HttpSecurity): SecurityFilterChain {
//		http
//			.csrf { it.disable() }
//			.cors { it.disable() }
//			.httpBasic { it.disable() }
//			.formLogin { it.disable() }
//			.logout { it.disable() }
//			.authorizeHttpRequests {
//				it.anyRequest().permitAll()
//			}
//			.addFilterBefore(MockAuthenticationFilter(), BasicAuthenticationFilter::class.java)
//
//		return http.build()
//	}
//
//	class MockAuthenticationFilter : OncePerRequestFilter() {
//		override fun doFilterInternal(
//			request: HttpServletRequest,
//			response: HttpServletResponse,
//			filterChain: FilterChain
//		) {
//			val userIdHeader = request.getHeader("X-User-Id")
//
//			if (userIdHeader != null) {
//				try {
//					val userId = UUID.fromString(userIdHeader)
//
//					// [핵심 수정] UUID가 아니라 User 엔티티 객체를 만들어야 함!
//					// DB 조회 없이 메모리 객체만 생성 (어차피 Controller는 id만 쓰거나 객체 자체만 필요함)
//					val mockUser = User(
//						id = userId,
//						kakaoId = 123456789L, // 더미 데이터
//						nickname = "StressTestUser", // 더미 데이터
//						role = UserRole.USER
//					)
//
//					// Principal 자리에 mockUser 객체를 주입
//					val authentication = UsernamePasswordAuthenticationToken(
//						mockUser,
//						null,
//						listOf(SimpleGrantedAuthority("ROLE_USER"))
//					)
//
//					SecurityContextHolder.getContext().authentication = authentication
//				} catch (e: Exception) {
//					// UUID 형식이 아니거나 파싱 실패 시 무시
//				}
//			}
//
//			filterChain.doFilter(request, response)
//		}
//	}
//}