package com.ournight.api_server.global.error.dto

data class ErrorResponse(
	val message: String,
	val code: String? = null
)

