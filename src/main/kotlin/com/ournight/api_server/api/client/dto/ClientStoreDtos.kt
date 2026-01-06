package com.ournight.api_server.api.client.dto

import java.util.UUID

//주점 목록 조회용 DTO (가벼운 정보)
data class ClientStoreSummaryResponse(
    val id: UUID,
    val name: String,
    val description: String?,
    val imageUrl: String?,
    val type: String,
    val latitude: Double,       // 위도
    val longitude: Double       // 경도
)

//주점 상세 조회용 DTO (상세 정보)
data class ClientStoreDetailResponse(
    val id: UUID,
    val name: String,
    val description: String?,
    val address: String,        // 상세 주소
    val bankName: String?,      // 계좌 정보 (없을 수 있으므로 nullable 권장)
    val accountNumber: String?  // 계좌 번호
)