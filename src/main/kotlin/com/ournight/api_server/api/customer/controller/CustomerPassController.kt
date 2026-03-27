package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.ActivatePassRequest
import com.ournight.api_server.api.customer.dto.CustomerPassResponse
import com.ournight.api_server.api.customer.dto.toResponse
import com.ournight.api_server.domain.pass.service.PassService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID


@RestController
@RequestMapping("/api/customer/stores/{storeId}/timeslots/{slotId}/pass")
class CustomerPassController(
    private val passService: PassService,
) {

    // 6자리 PIN 입력을 통한 패스 활성화
    @PostMapping("/activate")
    fun activatePass(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable slotId: UUID,
        @RequestBody @Valid request: ActivatePassRequest
    ): CustomerPassResponse {
        val passView = passService.issueAndActivatePass(
            userId = user.id!!,
            slotId = slotId,
            inputCode = request.code
        )

        return passView.toResponse()
    }

}