package com.ournight.api_server.domain.order.model

enum class OrderStatus(val description: String) {
    PENDING_PAYMENT("입금 대기 중"),
    COOKING("조리중"),
    SERVED("서빙 완료"),
    CANCELLED("취소됨")
}