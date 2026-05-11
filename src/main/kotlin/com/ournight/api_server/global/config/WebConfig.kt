package com.ournight.api_server.common.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig(
    @Value("\${aws.s3.local-storage-enabled:false}")
    private val localStorageEnabled: Boolean,
    @Value("\${aws.s3.local-storage-dir:build/local-uploads}")
    private val localStorageDir: String
) : WebMvcConfigurer {
    override fun addCorsMappings(registry: CorsRegistry) {
        registry.addMapping("/**")
            .allowedOrigins("http://localhost:3000", "https://ournight.co.kr") // 허용 프론트엔드 주소
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .exposedHeaders("X-Request-Id", "X-Pos-Stream-Watermark")
            .allowCredentials(true) // 인증 정보 포함 허용
    }

    override fun addResourceHandlers(registry: ResourceHandlerRegistry) {
        if (!localStorageEnabled) return

        registry.addResourceHandler("/local-uploads/**")
            .addResourceLocations("file:${localStorageDir.trimEnd('/')}/")
    }
}
