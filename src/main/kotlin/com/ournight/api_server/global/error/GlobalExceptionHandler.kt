package com.ournight.api_server.global.error

import com.ournight.api_server.global.error.exception.BusinessException
import jakarta.servlet.http.HttpServletRequest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime

@RestControllerAdvice
class GlobalExceptionHandler {
	
	private fun buildErrorResponse(
		message: String,
		code: String?,
		e: Exception? = null,
		request: HttpServletRequest? = null
	): ErrorResponse {
		val sw = StringWriter()
		e?.printStackTrace(PrintWriter(sw))
		
		return ErrorResponse(
			message,
			code,
			LocalDateTime.now(),
			request?.requestURI,
			request?.method,
			e?.javaClass?.simpleName,
			sw.toString().takeIf { e != null }
		)
	}

	@ExceptionHandler(BusinessException::class)
	fun handleBusinessException(
		e: BusinessException,
		request: HttpServletRequest
	): ResponseEntity<ErrorResponse> {
		return ResponseEntity
			.status(e.errorCode.status)
			.body(buildErrorResponse(
				e.message ?: e.errorCode.message,
				e.errorCode.name,
				e,
				request
			))
	}

	@ExceptionHandler(DataIntegrityViolationException::class)
	fun handleDataIntegrityViolationException(
		e: DataIntegrityViolationException,
		request: HttpServletRequest
	): ResponseEntity<ErrorResponse> {
		val message = e.message ?: ""
		
		// accountNumber unique constraint 위반 확인
		if (message.contains("stores_account_number_key") || 
			(message.contains("duplicate key value") && message.contains("account_number"))) {
			return ResponseEntity
				.status(ErrorCode.DUPLICATE_ACCOUNT_NUMBER.status)
				.body(buildErrorResponse(
					ErrorCode.DUPLICATE_ACCOUNT_NUMBER.message,
					ErrorCode.DUPLICATE_ACCOUNT_NUMBER.name,
					e,
					request
				))
		}
		
		// table_number unique constraint 위반 확인
		if (message.contains("uk_store_table_number") || 
			(message.contains("duplicate key value") && message.contains("table_number"))) {
			return ResponseEntity
				.status(ErrorCode.DUPLICATE_TABLE_NUMBER.status)
				.body(buildErrorResponse(
					ErrorCode.DUPLICATE_TABLE_NUMBER.message,
					ErrorCode.DUPLICATE_TABLE_NUMBER.name,
					e,
					request
				))
		}
		
		// 기타 DataIntegrityViolationException
		return ResponseEntity
			.status(ErrorCode.DATA_INTEGRITY_VIOLATION.status)
			.body(buildErrorResponse(
				"${ErrorCode.DATA_INTEGRITY_VIOLATION.message}: ${e.message}",
				ErrorCode.DATA_INTEGRITY_VIOLATION.name,
				e,
				request
			))
	}

	@ExceptionHandler(Exception::class)
	fun handleException(
		e: Exception,
		request: HttpServletRequest
	): ResponseEntity<ErrorResponse> {
		return ResponseEntity
			.status(ErrorCode.INTERNAL_SERVER_ERROR.status)
			.body(buildErrorResponse(
				ErrorCode.INTERNAL_SERVER_ERROR.message,
				ErrorCode.INTERNAL_SERVER_ERROR.name,
				e,
				request
			))
	}
}

