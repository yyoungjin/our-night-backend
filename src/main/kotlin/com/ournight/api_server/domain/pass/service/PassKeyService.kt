package com.ournight.api_server.domain.pass.service

import com.ournight.api_server.domain.pass.model.PassKey
import com.ournight.api_server.domain.pass.model.PassKeyType
import com.ournight.api_server.domain.pass.repository.PassKeyRepository
import com.ournight.api_server.domain.pass.view.PassKeyView
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class PassKeyService(
    private val passKeyRepository: PassKeyRepository
) {
    @Transactional
    fun getOrCreateActivationCode(slotId: UUID): PassKeyView {
        val passKey = passKeyRepository.findBySlotId(slotId)

        if (passKey != null) {
            return PassKeyView(passKey.value, passKey.type.name)
        }

        val newKey = PassKey(
            slotId = slotId,
            type = PassKeyType.PIN,
            value = generateRandomPin()
        )
        passKeyRepository.save(newKey)

        return PassKeyView(newKey.value, newKey.type.name)
    }

    @Transactional
    fun resetActivationCode(slotId: UUID): PassKeyView {
        val passKey = passKeyRepository.findBySlotId(slotId)
            ?: throw IllegalArgumentException("해당 슬롯의 코드가 아직 생성되지 않았음")

        val newPin = generateRandomPin()
        passKey.refresh(newPin, PassKeyType.PIN)

        return PassKeyView(passKey.value, passKey.type.name)
    }

    private fun generateRandomPin(): String = (100000..999999).random().toString()

}