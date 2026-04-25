package com.ournight.api_server.global.debug

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

@Component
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
        val requestId = request.getHeader(REQUEST_ID_HEADER)
            ?.takeIf { it.isNotBlank() }
            ?.take(REQUEST_ID_MAX_LENGTH)
            ?: UUID.randomUUID().toString()
        val start = System.currentTimeMillis()

        val method = request.method
        val uri = request.requestURI

        MDC.put("requestId", requestId)
        response.setHeader(REQUEST_ID_HEADER, requestId)

        log.info("[HTTP-IN] {} {}", method, uri)

        try {
            filterChain.doFilter(request, response)
        } catch (e: Exception) {
            log.error(
                "[HTTP-ERR] {} {} ex={}",
                method,
                uri,
                e.javaClass.simpleName,
                e
            )
            throw e
        } finally {
            val elapsed = System.currentTimeMillis() - start

            if (elapsed >= 3000) {
                log.warn(
                    "[HTTP-OUT] {} {} status={} {}ms SLOW",
                    method,
                    uri,
                    response.status,
                    elapsed
                )
            } else {
                log.info(
                    "[HTTP-OUT] {} {} status={} {}ms",
                    method,
                    uri,
                    response.status,
                    elapsed
                )
            }

            MDC.remove("requestId")
        }
    }

    companion object {
        private const val REQUEST_ID_HEADER = "X-Request-Id"
        private const val REQUEST_ID_MAX_LENGTH = 128
    }
}
