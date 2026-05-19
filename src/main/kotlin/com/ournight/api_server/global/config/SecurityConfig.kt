package com.ournight.api_server.common.config

import com.ournight.api_server.global.jwt.JwtFilter
import com.ournight.api_server.global.jwt.MockAuthFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter

@Configuration
@EnableWebSecurity
@Profile("!local & !loadtest")
class SecurityConfig(
    private val jwtFilter: JwtFilter,
    private val mockAuthFilter: MockAuthFilter?
) {
    @Bean
    fun filterChain(http: HttpSecurity): SecurityFilterChain {
        http.csrf { it.disable() }
        http.cors { }
        http.sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }

        if (mockAuthFilter != null) {
            http.addFilterBefore(mockAuthFilter, UsernamePasswordAuthenticationFilter::class.java)
        }

        http.authorizeHttpRequests {
            it.requestMatchers(HttpMethod.GET, "/", "/api/health", "/api/version").permitAll()
            it.requestMatchers("/api/auth/**").permitAll()
            it.requestMatchers(HttpMethod.GET, "/api/customer/stores/scraps").authenticated()
            it.requestMatchers(HttpMethod.GET, "/api/customer/stores", "/api/customer/stores/*", "/api/customer/stores/*/menus", "/api/customer/stores/*/guestbook").permitAll()
            it.requestMatchers(HttpMethod.GET, "/api/pos/*/notifications/subscribe").permitAll()
            it.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
            it.requestMatchers(HttpMethod.GET, "/api/admin/users/bootstrap-kakao-admin").permitAll()
            it.anyRequest().authenticated()
        }.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter::class.java)

        return http.build()
    }
}
