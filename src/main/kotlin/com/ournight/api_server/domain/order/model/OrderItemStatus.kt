package com.ournight.api_server.domain.order.model

enum class OrderItemStatus(val description: String) {
    READY("준비 대기"),
    COOKING("조리 중"),
    COOKED("조리 완료"),
    SERVED("서빙 완료")
}