package com.ournight.api_server.api.admin.dto

import java.util.UUID

data class AdminStoreHostResponse(
    val storeId: UUID,
    val name: String,
    val type: String,
    val isActive: Boolean,
    val hostUserId: UUID,
    val hostKakaoId: Long,
    val hostNickname: String,
)

data class AdminStoreHostTransferRequest(
    val targetUserId: UUID,
)
