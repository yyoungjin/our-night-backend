package com.ournight.api_server.domain.venue.service

import com.ournight.api_server.api.host.dto.VenueCreateRequest
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class VenueService(
    private val venueRepository: VenueRepository
) {
    fun getVenue(venueId: UUID): Venue {
        return venueRepository.findById(venueId)
            .orElseThrow { IllegalArgumentException("존재하지 않는 장소입니다. ID: $venueId") }
    }

    fun getAllPartnerVenues(): List<Venue> {
        return venueRepository.findAllByIsPartnerTrue()
    }

    // [FESTIVAL용] 임시 장소 생성: 축제 주점 생성 시, 지도 좌표를 찍기 위해 생성
    @Transactional
    fun createTemporaryVenue(request: VenueCreateRequest): Venue {
        val temporaryVenue = Venue(
            name = request.name,
            address = request.address,
            latitude = request.latitude,
            longitude = request.longitude,
            detailLocation = request.detailLocation, // "부스 1~3번" 등 상세 설명
            isPartner = false // 중요: 임시 장소임을 명시
        )
        return venueRepository.save(temporaryVenue)
    }

    // 관리자가 DB에 미리 등록해두는 실제 술집 데이터
    @Transactional
    fun createPartnerVenue(request: VenueCreateRequest): Venue {
        val partnerVenue = Venue(
            name = request.name,
            address = request.address,
            latitude = request.latitude,
            longitude = request.longitude,
            detailLocation = request.detailLocation,
            isPartner = true // 중요: 실제 제휴 가게
        )
        return venueRepository.save(partnerVenue)
    }

    @Transactional
    fun deleteVenue(venueId: UUID) {
        if (!venueRepository.existsById(venueId)) {
            throw IllegalArgumentException("삭제하려는 장소가 존재하지 않습니다.")
        }
        // TODO: 실제 운영 시에는 해당 Venue를 참조하는 Store가 있는지 확인하는 로직이 필요
        venueRepository.deleteById(venueId)
    }
}