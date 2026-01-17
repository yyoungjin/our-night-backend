package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.call.model.CallStatus
import java.time.LocalDateTime
import java.util.UUID

// 호출 옵션 생성 및 수정
data class CallOptionSaveRequest(
    val name: String,
    val isActive: Boolean = true,
)

// 홀에서 보는 호출 현황 응답
data class HallCallRequestResponse(
    val requestId: UUID,
    val tableNumber: Int,
    val optionName: String,
    val status: CallStatus,
    val createdAt: LocalDateTime
)