package com.ournight.api_server.common.config

import com.ournight.api_server.global.debug.RequestMappingInterceptor
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig(
    private val requestMappingInterceptor: RequestMappingInterceptor
) : WebMvcConfigurer {
    override fun addCorsMappings(registry: CorsRegistry) {
        registry.addMapping("/**")
            .allowedOrigins("http://localhost:3000", "https://ournight.co.kr") // 허용 프론트엔드 주소
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .allowCredentials(true) // 인증 정보 포함 허용
    }

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(requestMappingInterceptor)
            .addPathPatterns("/**")
            .excludePathPatterns(
                "/actuator/**",
                "/favicon.ico",
                "/error"
            )
    }
}