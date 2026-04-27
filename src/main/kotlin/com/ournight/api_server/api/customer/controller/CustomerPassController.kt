package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.ActivatePassRequest
import com.ournight.api_server.api.customer.dto.CustomerPassStatusResponse
import com.ournight.api_server.api.customer.dto.CustomerPassResponse
import com.ournight.api_server.api.customer.dto.toResponse
import com.ournight.api_server.api.customer.dto.toStatusResponse
import com.ournight.api_server.domain.pass.service.PassService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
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

    /** 해당 스토어·슬롯에 대해 로그인 유저의 패스 존재 여부 및 활성(주문 가능) 여부 */
    @GetMapping
    fun getPassStatus(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable slotId: UUID,
    ): CustomerPassStatusResponse {
        return passService.getPassStatus(user.id!!, storeId, slotId).toStatusResponse()
    }

    @PostMapping
    fun issuePass(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable slotId: UUID,
    ): CustomerPassResponse {
        val passView = passService.issuePass(
            userId = user.id!!,
            storeId = storeId,
            slotId = slotId,
        )

        return passView.toResponse()
    }

    // PIN 입력을 통한 패스 활성화
    @PostMapping("/activate")
    fun activatePass(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
        @PathVariable slotId: UUID,
        @RequestBody @Valid request: ActivatePassRequest
    ): CustomerPassResponse {
        val passView = passService.activatePass(
            userId = user.id!!,
            storeId = storeId,
            slotId = slotId,
            inputCode = request.code
        )

        return passView.toResponse()
    }

}
