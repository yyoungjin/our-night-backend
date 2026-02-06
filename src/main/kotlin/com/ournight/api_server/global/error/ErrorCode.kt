package com.ournight.api_server.global.error

import org.springframework.http.HttpStatus

enum class ErrorCode(
	val status: HttpStatus,
	val code: String,
	val message: String,
) {
	// 공통
	INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_001", "서버 내부 오류가 발생했습니다."),

	// 무결성
	DATA_INTEGRITY_VIOLATION(HttpStatus.CONFLICT, "DB_001", "데이터 무결성 위반"),

	// 스토어
	DUPLICATE_ACCOUNT_NUMBER(HttpStatus.CONFLICT, "STORE_001", "이미 등록된 계좌 번호입니다."),
	DUPLICATE_TABLE_NUMBER(HttpStatus.CONFLICT, "STORE_002", "이미 등록된 테이블 번호입니다."),

	STORE_NOT_FOUND(HttpStatus.NOT_FOUND, "STORE_003", "존재하지 않는 스토어입니다."),
	CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "STORE_004", "존재하지 않는 카테고리입니다."),
	MENU_NOT_FOUND(HttpStatus.NOT_FOUND, "STORE_005", "존재하지 않는 메뉴입니다."),
	CATEGORY_STORE_MISMATCH(HttpStatus.BAD_REQUEST, "STORE_006", "해당 카테고리는 이 스토어에 속하지 않습니다."),

	// 카트/주문
	CART_VERSION_MISMATCH(HttpStatus.CONFLICT, "ORDER_001", "장바구니 버전이 변경되었습니다."),
	ORDER_ALREADY_EXISTS(HttpStatus.CONFLICT, "ORDER_002", "이미 처리된 주문입니다."),
	CART_LOCKED(HttpStatus.LOCKED, "ORDER_003", "다른 요청 처리 중입니다. 잠시 후 다시 시도해주세요."),
	RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "ORDER_004", "요청이 너무 많습니다."),
	OUT_OF_STOCK(HttpStatus.CONFLICT, "ORDER_005", "일부 메뉴의 재고가 부족합니다."),
	;
}

