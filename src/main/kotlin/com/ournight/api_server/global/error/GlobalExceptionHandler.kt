package com.ournight.api_server.global.error

import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {

	@ExceptionHandler(BusinessException::class)
	fun handleBusinessException(e: BusinessException): ResponseEntity<ErrorResponse> {
		return ResponseEntity
			.status(e.errorCode.status)
			.body(ErrorResponse(
				e.message ?: e.errorCode.message,
				e.errorCode.name
			))
	}

	@ExceptionHandler(DataIntegrityViolationException::class)
	fun handleDataIntegrityViolationException(e: DataIntegrityViolationException): ResponseEntity<ErrorResponse> {
		val message = e.message ?: ""
		
		// accountNumber unique constraint 위반 확인
		if (message.contains("stores_account_number_key") || 
			(message.contains("duplicate key value") && message.contains("account_number"))) {
			return ResponseEntity
				.status(ErrorCode.DUPLICATE_ACCOUNT_NUMBER.status)
				.body(ErrorResponse(
					ErrorCode.DUPLICATE_ACCOUNT_NUMBER.message,
					ErrorCode.DUPLICATE_ACCOUNT_NUMBER.name
				))
		}
		
		// 기타 DataIntegrityViolationException
		return ResponseEntity
			.status(ErrorCode.DATA_INTEGRITY_VIOLATION.status)
			.body(ErrorResponse(
				"${ErrorCode.DATA_INTEGRITY_VIOLATION.message}: ${e.message}",
				ErrorCode.DATA_INTEGRITY_VIOLATION.name
			))
	}

	@ExceptionHandler(Exception::class)
	fun handleException(e: Exception): ResponseEntity<ErrorResponse> {
		return ResponseEntity
			.status(ErrorCode.INTERNAL_SERVER_ERROR.status)
			.body(ErrorResponse(
				ErrorCode.INTERNAL_SERVER_ERROR.message,
				ErrorCode.INTERNAL_SERVER_ERROR.name
			))
	}
}

