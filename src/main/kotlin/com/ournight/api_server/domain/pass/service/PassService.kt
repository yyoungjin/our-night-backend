package com.ournight.api_server.domain.pass.service

import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.pass.repository.PassKeyRepository
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.pass.view.PassView
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

@Service
@Transactional
class PassService(
    private val slotRepository: StoreTimeSlotRepository,
    private val passRepository: PassRepository,
    private val passKeyRepository: PassKeyRepository
) {

    fun activatePass(userId: UUID, slotId: UUID, inputCode: String): PassView {
        // 1. 해당 슬롯의 PassKey 검증
        val passKey = passKeyRepository.findBySlotId(slotId)
            ?: throw IllegalArgumentException("해당 타임슬롯에 설정된 입장 코드가 없음")

        // 2. PIN 번호 일치 여부 확인 (QR 확장성 부분)
        if (passKey.value != inputCode) {
            throw IllegalArgumentException("입장 코드가 일치하지 않음")
        }

        // 3. 유저의 Pass 조회
        val pass = passRepository.findByUserIdAndTimeSlotId(userId, slotId)
            ?: throw IllegalArgumentException("해당 유저의 유효한 패스를 찾을 수 없음")

        // 4. 이미 활성화 되었거나 만료되었는지 검증
        if (pass.status != PassStatus.INACTIVE) {
            throw IllegalStateException("현재 활성화할 수 없는 상태의 패스임 (상태: ${pass.status})")
        }

        val slot = slotRepository.findById(slotId)
            .orElseThrow { BusinessException(ErrorCode.TIMESLOT_INVALID, "timeSlot not found") }

        // 5. 패스 활성화
        pass.activate(timeLimitMinutes = slot.store.timeLimit.toLong())

        return PassView(
            id = pass.id!!,
            status = pass.status.name,
            activatedAt = pass.activatedAt,
            expiredAt = pass.expiresAt
        )
    }
}