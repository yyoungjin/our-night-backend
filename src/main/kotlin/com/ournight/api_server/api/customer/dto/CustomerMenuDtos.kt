package com.ournight.api_server.api.customer.dto

import java.math.BigDecimal
import java.util.UUID

data class CustomerMenuDetailResponse(
    val id: UUID,
    val name: String,
    val price: BigDecimal,
    val description: String?,
    val imageUrl: String?,
    val isSoldOut: Boolean, // status가 SOLD_OUT이면 true로 변환해서 전달
    val isRecommended: Boolean
)