package com.ournight.api_server.common.config

import com.ournight.api_server.global.jwt.JwtFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter

@Configuration
@EnableWebSecurity
class SecurityConfig(
    private val jwtFilter: JwtFilter
) {
    @Bean
    fun filterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                // 1. 인증(Auth) 관련은 모두 허용
                it.requestMatchers("/api/auth/**").permitAll()

                it.requestMatchers(
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/v3/api-docs/**"
                ).permitAll()

//                // 2. 팝업주점 기본 정보(상세 페이지)는 누구나 조회 가능
//                it.requestMatchers(HttpMethod.GET, "/api/stores/{storeId}").permitAll()
//
//                // 3. 팝업주점 현황은 인증된 유저만 가능
//                it.requestMatchers(HttpMethod.GET, "/api/stores/{storeId}/status").authenticated()

                // 그 외 모든 요청 인증 필요
                it.anyRequest().authenticated()
            }
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter::class.java)

        return http.build()
    }
}