package com.ournight.api_server.api.host.controller

import com.ournight.api_server.api.host.dto.ActivationCodeResponse
import com.ournight.api_server.api.host.dto.toResponse
import com.ournight.api_server.domain.pass.service.PassKeyService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/host/stores/{storeId}/timeslots/{slotId}/activation-code")
class HostPassController(
    private val passKeyService: PassKeyService,
) {

    // activation code 조회 (없으면 생성해서 반환)
    @GetMapping
    fun getActivationCode(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable slotId: UUID
    ): ActivationCodeResponse {
        val view = passKeyService.getOrCreateActivationCode(slotId)
        return view.toResponse() // Mapper 적용
    }

    // activation code 초기화 및 새 코드 전달
    @PostMapping("/reset")
    fun resetActivationCode(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable slotId: UUID
    ): ActivationCodeResponse {
        val view = passKeyService.resetActivationCode(slotId)
        return view.toResponse() // Mapper 적용
    }
}