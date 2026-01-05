package com.ournight.api_server.global.error

import java.time.LocalDateTime

data class ErrorResponse(
	val message: String,
	val code: String? = null,
	// 디버깅용 정보 (임시)
	val timestamp: LocalDateTime? = null,
	val path: String? = null,
	val method: String? = null,
	val error: String? = null,
	val stackTrace: String? = null
)

