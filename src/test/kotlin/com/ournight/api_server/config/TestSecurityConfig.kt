//package com.ournight.api_server.config
//
//import org.springframework.boot.test.context.TestConfiguration
//import org.springframework.context.annotation.Bean
//import com.ournight.api_server.domain.user.model.User
//import com.ournight.api_server.domain.user.model.UserRole
//import jakarta.servlet.FilterChain
//import jakarta.servlet.http.HttpServletRequest
//import jakarta.servlet.http.HttpServletResponse
//import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
//import org.springframework.security.config.annotation.web.builders.HttpSecurity
//import org.springframework.security.config.http.SessionCreationPolicy
//import org.springframework.security.core.context.SecurityContextHolder
//import org.springframework.security.web.SecurityFilterChain
//import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
//import org.springframework.web.filter.OncePerRequestFilter
//import java.util.UUID
//
//@TestConfiguration
//class TestSecurityConfig {
//    companion object {
//        val TEST_USER_ID: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")
//    }
//
//    @Bean
//    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
//        http
//            .csrf { it.disable() }
//            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
//            .authorizeHttpRequests { it.anyRequest().permitAll() }
//            .addFilterBefore(TestAuthFilter(), UsernamePasswordAuthenticationFilter::class.java)
//        return http.build()
//    }
//
//    private class TestAuthFilter : OncePerRequestFilter() {
//        override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
//            val user = User(
//                id = TEST_USER_ID,
//                kakaoId = 1241243430L, // seed에서 사용할 ID와 일치
//                nickname = "테스트유저",
//                role = UserRole.USER
//            )
//            val auth = UsernamePasswordAuthenticationToken(user, "N/A", emptyList())
//            SecurityContextHolder.getContext().authentication = auth
//            chain.doFilter(req, res)
//        }
//
//        private fun newUser(id: UUID): User {
//            // User ctor가 다르면 여기만 맞추면 됨
//            val u = User::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
//            val f = u.javaClass.getDeclaredField("id").apply { isAccessible = true }
//            f.set(u, id)
//            return u
//        }
//    }
//}