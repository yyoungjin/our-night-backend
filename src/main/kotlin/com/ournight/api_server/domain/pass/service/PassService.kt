package com.ournight.api_server.domain.pass.service

import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.pass.repository.PassKeyRepository
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.pass.view.PassView
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.user.repository.UserRepository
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
    private val passKeyRepository: PassKeyRepository,
    private val userRepository: UserRepository,
) {

    fun issueAndActivatePass(userId: UUID, slotId: UUID, inputCode: String): PassView {
        val slot = slotRepository.findById(slotId)
            .orElseThrow { BusinessException(ErrorCode.TIMESLOT_INVALID, "timeSlot not found") }

        val passKey = passKeyRepository.findBySlotId(slotId)
            ?: throw IllegalArgumentException("해당 타임슬롯에 설정된 입장 코드가 없음")

        if (passKey.value != inputCode) {
            throw IllegalArgumentException("입장 코드가 일치하지 않음")
        }

        val user = userRepository.findById(userId)
            .orElseThrow { BusinessException(ErrorCode.USER_NOT_FOUND, "user not found") }

        val existingPass = passRepository.findByUserIdAndTimeSlotId(userId, slotId)

        val pass = when {
            existingPass == null -> {
                val newPass = Pass(
                    user = user,
                    timeSlot = slot,
                    status = PassStatus.INACTIVE,
                )
                passRepository.save(newPass)
            }

            existingPass.status == PassStatus.INACTIVE -> {
                existingPass
            }

            existingPass.status == PassStatus.ACTIVATED -> {
                return PassView(
                    id = existingPass.id!!,
                    status = existingPass.status.name,
                    activatedAt = existingPass.activatedAt,
                    expiredAt = existingPass.expiresAt
                )
            }

            existingPass.status == PassStatus.EXPIRED -> {
                throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE, "pass is expired")
            }

            else -> {
                throw BusinessException(ErrorCode.PASS_NOT_ORDERABLE, "pass error")
            }
        }

        pass.activate(timeLimitMinutes = slot.store.timeLimit.toLong())

        return PassView(
            id = pass.id!!,
            status = pass.status.name,
            activatedAt = pass.activatedAt,
            expiredAt = pass.expiresAt
        )
    }
}