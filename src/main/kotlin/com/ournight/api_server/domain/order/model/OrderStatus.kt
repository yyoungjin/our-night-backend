package com.ournight.api_server.domain.order.model

enum class OrderStatus(val description: String) {
    PENDING_PAYMENT("입금 대기 중"),
    PAYMENT_VERIFICATION("입금 확인 요청"),
    CONFIRMED("조리중"),
    COMPLETED("서빙 완료"),
    CANCELLED("취소됨")
}