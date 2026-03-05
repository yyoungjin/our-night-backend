package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.call.model.CallStatus
import java.time.LocalDateTime
import java.util.UUID



// 호출 요청 생성 (Customer용)
data class CustomerCallCreateRequest(
    val tableId: UUID,
    val optionId: UUID
)

data class CustomerCallOptionResponse(
    val id: UUID,
    val name: String
)

// 호출 상태 변경 (Host용 - 수락/완료)

// 호출 옵션 생성 및 수정
data class HostCallOptionUpsertRequest(
    val name: String,
    val isActive: Boolean = true,
)


// 홀에 들어온 호출 요청 응답 (Host 화면용)
data class HallCallRequestResponse(
    val id: UUID,
    val tableNumber: Int, // 테이블 번호 (StoreTable에 있다고 가정)
    val optionName: String,
    val status: CallStatus,
    val createdAt: LocalDateTime
)