package com.ournight.api_server.api.customer.dto

import com.ournight.api_server.domain.pass.view.PassView
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.LocalDateTime
import java.util.UUID

// 요청 DTO: 검증 어노테이션 추가
data class ActivatePassRequest(
    @field:NotBlank(message = "인증 코드는 필수임")
    @field:Size(min = 6, max = 6, message = "인증 코드는 6자리여야 함")
    val code: String
)

// 응답 DTO
data class CustomerPassResponse(
    val passId: UUID,
    val status: String,
    val activatedAt: LocalDateTime?,
    val expiredAt: LocalDateTime?
)

// Mapper
fun PassView.toResponse() = CustomerPassResponse(
    passId = this.id,
    status = this.status,
    activatedAt = this.activatedAt,
    expiredAt = this.expiredAt
)