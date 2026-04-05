package com.ournight.api_server.global.debug

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

@Component
@Profile("debug")
class RequestTracingFilter : OncePerRequestFilter() {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val uri = request.requestURI
        return uri.startsWith("/actuator") ||
                uri.startsWith("/favicon.ico") ||
                uri.startsWith("/error")
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val traceId = UUID.randomUUID().toString().take(8)
        val start = System.currentTimeMillis()

        val method = request.method
        val uri = request.requestURI
        val query = request.queryString?.let { "?$it" } ?: ""

        MDC.put("traceId", traceId)

        log.info("[HTTP-IN] {} {}{}", method, uri, query)

        try {
            filterChain.doFilter(request, response)
        } catch (e: Exception) {
            log.error(
                "[HTTP-ERR] {} {}{} ex={}",
                method,
                uri,
                query,
                e.javaClass.simpleName,
                e
            )
            throw e
        } finally {
            val elapsed = System.currentTimeMillis() - start

            if (elapsed >= 3000) {
                log.warn(
                    "[HTTP-OUT] {} {}{} status={} {}ms SLOW",
                    method,
                    uri,
                    query,
                    response.status,
                    elapsed
                )
            } else {
                log.info(
                    "[HTTP-OUT] {} {}{} status={} {}ms",
                    method,
                    uri,
                    query,
                    response.status,
                    elapsed
                )
            }

            MDC.clear()
        }
    }
}