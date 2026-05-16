package com.ournight.api_server.domain.venue.repository

import com.ournight.api_server.domain.venue.model.Venue
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface VenueRepository : JpaRepository<Venue, UUID> {
    // 제휴된 가게들만 조회 (일일호프 장소 목록용)
    fun findAllByIsPartnerTrue(): List<Venue>

    // 이름으로 검색
    fun findByNameContaining(name: String): List<Venue>

    fun findByNameAndAddress(name: String, address: String): Venue?
}
