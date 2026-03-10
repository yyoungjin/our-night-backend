package com.ournight.api_server.api.host.dto

import com.ournight.api_server.domain.pass.view.PassKeyView

data class ActivationCodeResponse(
    val code: String,
    val type: String
)

// Mapper: Domain View -> API Response
fun PassKeyView.toResponse(): ActivationCodeResponse {
    return ActivationCodeResponse(
        code = this.code,
        type = this.type
    )
}