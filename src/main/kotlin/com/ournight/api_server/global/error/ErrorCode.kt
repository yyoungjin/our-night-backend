package com.ournight.api_server.global.error

import org.springframework.http.HttpStatus

enum class ErrorCode(
	val status: HttpStatus,
	val message: String
) {
	// 공통 에러
	INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
	
	// 데이터 무결성 에러
	DATA_INTEGRITY_VIOLATION(HttpStatus.CONFLICT, "데이터 무결성 제약 조건 위반"),
	DUPLICATE_ACCOUNT_NUMBER(HttpStatus.CONFLICT, "이미 등록된 accountNumber입니다."),
	DUPLICATE_TABLE_NUMBER(HttpStatus.CONFLICT, "해당 store에 이미 등록된 table_number입니다."),
	
	// 비즈니스 에러
	BUSINESS_EXCEPTION(HttpStatus.BAD_REQUEST, "비즈니스 규칙 위반"),
}

