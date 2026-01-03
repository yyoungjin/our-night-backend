package com.ournight.api_server.global.error

import com.ournight.api_server.global.error.dto.ErrorResponse
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {

	@ExceptionHandler(DataIntegrityViolationException::class)
	fun handleDataIntegrityViolationException(e: DataIntegrityViolationException): ResponseEntity<ErrorResponse> {
		val message = e.message ?: ""
		
		// accountNumber unique constraint 위반 확인
		if (message.contains("stores_account_number_key") || 
			message.contains("duplicate key value") && message.contains("account_number")) {
			return ResponseEntity
				.status(HttpStatus.CONFLICT)
				.body(ErrorResponse(
					message = "이미 등록된 accountNumber입니다.",
					code = "DUPLICATE_ACCOUNT_NUMBER"
				))
		}
		
		// 기타 DataIntegrityViolationException
		return ResponseEntity
			.status(HttpStatus.CONFLICT)
			.body(ErrorResponse(
				message = "데이터 무결성 제약 조건 위반: ${e.message}",
				code = "DATA_INTEGRITY_VIOLATION"
			))
	}
}

