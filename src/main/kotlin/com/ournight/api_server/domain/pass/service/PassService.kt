package com.ournight.api_server.domain.pass.service

import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.pass.repository.PassKeyRepository
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.pass.view.PassStatusView
import com.ournight.api_server.domain.pass.view.PassView
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class PassService(
    private val slotRepository: StoreTimeSlotRepository,
    private val passRepository: PassRepository,
    private val passKeyRepository: PassKeyRepository,
    private val userRepository: UserRepository,
) {

    @Transactional(readOnly = true)
    fun getPassStatus(userId: UUID, storeId: UUID, slotId: UUID): PassStatusView {
        slotRepository.findByIdAndStore_Id(slotId, storeId)
            ?: throw BusinessException(ErrorCode.TIMESLOT_INVALID, "해당 스토어의 타임슬롯이 아닙니다.")

        val pass = passRepository.findByUserIdAndTimeSlotId(userId, slotId)
            ?: return PassStatusView(
                slotId = slotId,
                hasPass = false,
                status = null,
                orderable = false,
                passId = null,
                activatedAt = null,
                expiresAt = null,
            )

        return PassStatusView(
            slotId = slotId,
            hasPass = true,
            status = pass.status.name,
            orderable = pass.isOrderable(),
            passId = pass.id,
            activatedAt = pass.activatedAt,
            expiresAt = pass.expiresAt,
        )
    }

    fun activatePass(userId: UUID, storeId: UUID, slotId: UUID, inputCode: String): PassView {
        val slot = slotRepository.findByIdAndStore_Id(slotId, storeId)
            ?: throw BusinessException(ErrorCode.TIMESLOT_INVALID, "해당 스토어의 타임슬롯이 아닙니다.")

        val passKey = passKeyRepository.findBySlotId(slotId)
            ?: throw BusinessException(ErrorCode.PASS_KEY_NOT_FOUND)

        // 2. PIN 번호 일치 여부 확인 (QR 확장성 부분)
        if (passKey.value != inputCode) {
            throw BusinessException(ErrorCode.PASS_CODE_MISMATCH)
        }

        val user = userRepository.findById(userId)
            .orElseThrow { BusinessException(ErrorCode.BAD_REQUEST, message = "유저를 찾을 수 없음") }

        val pass: Pass = passRepository.findByUserIdAndTimeSlotId(userId, slotId)
            ?: passRepository.save(Pass(user = user, timeSlot = slot))

        if (pass.status == PassStatus.ACTIVATED && pass.isOrderable()) {
            return toPassView(pass)
        }

        if (pass.status == PassStatus.EXPIRED || (pass.status == PassStatus.ACTIVATED && !pass.isOrderable())) {
            pass.status = PassStatus.INACTIVE
            pass.activatedAt = null
            pass.expiresAt = null
        }

        if (pass.status != PassStatus.INACTIVE) {
            throw BusinessException(
                ErrorCode.PASS_INVALID_STATE,
                details = mapOf("status" to pass.status.name),
            )
        }

        pass.activate(timeLimitMinutes = slot.store.timeLimit.toLong())

        return toPassView(pass)
    }

    fun issuePass(userId: UUID, storeId: UUID, slotId: UUID): PassView {
        val slot = slotRepository.findByIdAndStore_Id(slotId, storeId)
            ?: throw BusinessException(ErrorCode.TIMESLOT_INVALID, "해당 스토어의 타임슬롯이 아닙니다.")

        val user = userRepository.findById(userId)
            .orElseThrow { BusinessException(ErrorCode.BAD_REQUEST, message = "유저를 찾을 수 없음") }

        val pass = passRepository.findByUserIdAndTimeSlotId(userId, slotId)
            ?: passRepository.save(Pass(user = user, timeSlot = slot))

        if (pass.status == PassStatus.EXPIRED || (pass.status == PassStatus.ACTIVATED && !pass.isOrderable())) {
            pass.status = PassStatus.INACTIVE
            pass.activatedAt = null
            pass.expiresAt = null
        }

        return toPassView(pass)
    }

    private fun toPassView(pass: Pass) = PassView(
        id = pass.id!!,
        slotId = pass.timeSlot.id!!,
        status = pass.status.name,
        activatedAt = pass.activatedAt,
        expiredAt = pass.expiresAt
    )
}
