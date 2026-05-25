package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.call.repository.CallOptionRepository
import com.ournight.api_server.domain.call.repository.CallRequestRepository
import com.ournight.api_server.domain.guestbook.repository.GuestbookEntryRepository
import com.ournight.api_server.domain.order.repository.IssueRepository
import com.ournight.api_server.domain.order.repository.MenuSalesSummaryRepository
import com.ournight.api_server.domain.order.repository.OrderItemChangeRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.order.repository.StoreSalesSummaryRepository
import com.ournight.api_server.domain.pass.repository.PassKeyRepository
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTimeSlotOverlapProjection
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreMenuCategoryRepository
import com.ournight.api_server.domain.store.repository.StoreScrapRepository
import com.ournight.api_server.domain.store.repository.StoreTableZoneRepository
import com.ournight.api_server.domain.university.model.University
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.service.VenueService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class StoreServiceByDateTest {
    private lateinit var storeRepository: StoreRepository
    private lateinit var storeService: StoreService

    @BeforeEach
    fun setUp() {
        storeRepository = Mockito.mock(StoreRepository::class.java)

        storeService = StoreService(
            storeRepository = storeRepository,
            storeMenuCategoryRepository = Mockito.mock(StoreMenuCategoryRepository::class.java),
            venueService = Mockito.mock(VenueService::class.java),
            passRepository = Mockito.mock(PassRepository::class.java),
            passKeyRepository = Mockito.mock(PassKeyRepository::class.java),
            callOptionRepository = Mockito.mock(CallOptionRepository::class.java),
            callRequestRepository = Mockito.mock(CallRequestRepository::class.java),
            sessionParticipantRepository = Mockito.mock(SessionParticipantRepository::class.java),
            tableSessionRepository = Mockito.mock(TableSessionRepository::class.java),
            orderRepository = Mockito.mock(OrderRepository::class.java),
            orderItemRepository = Mockito.mock(OrderItemRepository::class.java),
            orderItemChangeRepository = Mockito.mock(OrderItemChangeRepository::class.java),
            issueRepository = Mockito.mock(IssueRepository::class.java),
            storeSalesSummaryRepository = Mockito.mock(StoreSalesSummaryRepository::class.java),
            menuSalesSummaryRepository = Mockito.mock(MenuSalesSummaryRepository::class.java),
            storeMenuRepository = Mockito.mock(StoreMenuRepository::class.java),
            storeTableRepository = Mockito.mock(StoreTableRepository::class.java),
            storeTableZoneRepository = Mockito.mock(StoreTableZoneRepository::class.java),
            storeScrapRepository = Mockito.mock(StoreScrapRepository::class.java),
            guestbookEntryRepository = Mockito.mock(GuestbookEntryRepository::class.java),
            userRepository = Mockito.mock(UserRepository::class.java),
        )
    }

    @Test
    fun `요청 날짜와 겹치는 슬롯이 있는 활성 스토어만 반환한다`() {
        val targetDate = LocalDate.of(2026, 5, 17)
        val dayStart = targetDate.atStartOfDay()
        val dayEnd = targetDate.plusDays(1).atStartOfDay()

        val activeOverlapping = createStore(
            isActive = true,
            address = "서울시 동대문구",
            slots = listOf(
                dayStart.plusHours(10) to dayStart.plusHours(12),
            )
        )
        val activeNonOverlapping = createStore(
            isActive = true,
            address = "서울시 성북구",
            slots = listOf(
                dayStart.minusDays(1).plusHours(10) to dayStart.minusDays(1).plusHours(12),
            )
        )
        val inactiveOverlapping = createStore(
            isActive = false,
            address = "서울시 관악구",
            slots = listOf(
                dayStart.plusHours(15) to dayStart.plusHours(16),
            )
        )
        val addressMissingOverlapping = createStore(
            isActive = true,
            address = "",
            slots = listOf(
                dayStart.plusHours(18) to dayStart.plusHours(19),
            )
        )

        Mockito.`when`(storeRepository.findActiveStoresByDate(dayStart, dayEnd))
            .thenReturn(
                listOf(
                    activeOverlapping,
                    activeNonOverlapping,
                    inactiveOverlapping,
                    addressMissingOverlapping,
                )
            )

        val result = storeService.getActiveStoresByDate(targetDate)

        assertThat(result).containsExactly(activeOverlapping)
    }

    @Test
    fun `자정을 넘기는 슬롯은 다음날 조회에도 포함된다`() {
        val targetDate = LocalDate.of(2026, 5, 17)
        val dayStart = targetDate.atStartOfDay()
        val dayEnd = targetDate.plusDays(1).atStartOfDay()

        val overnightStore = createStore(
            isActive = true,
            address = "서울시 마포구",
            slots = listOf(
                dayStart.minusHours(2) to dayStart.plusHours(2),
            )
        )

        Mockito.`when`(storeRepository.findActiveStoresByDate(dayStart, dayEnd))
            .thenReturn(listOf(overnightStore))

        val result = storeService.getActiveStoresByDate(targetDate)

        assertThat(result).containsExactly(overnightStore)
    }

    @Test
    fun `위경도 박스 조회는 경계 포함으로 활성 스토어만 반환한다`() {
        val insideStore = createStore(
            isActive = true,
            address = "서울시 동대문구",
            latitude = 37.55,
            longitude = 127.03,
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 18, 0) to LocalDateTime.of(2026, 5, 17, 20, 0),
            )
        )
        val boundaryStore = createStore(
            isActive = true,
            address = "서울시 성동구",
            latitude = 37.50,
            longitude = 127.00,
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 21, 0) to LocalDateTime.of(2026, 5, 17, 23, 0),
            )
        )
        val outsideStore = createStore(
            isActive = true,
            address = "서울시 마포구",
            latitude = 38.10,
            longitude = 127.03,
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 19, 0) to LocalDateTime.of(2026, 5, 17, 21, 0),
            )
        )
        val inactiveStore = createStore(
            isActive = false,
            address = "서울시 종로구",
            latitude = 37.60,
            longitude = 127.01,
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 19, 0) to LocalDateTime.of(2026, 5, 17, 21, 0),
            )
        )
        val blankAddressStore = createStore(
            isActive = true,
            address = "   ",
            latitude = 37.60,
            longitude = 127.01,
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 19, 0) to LocalDateTime.of(2026, 5, 17, 21, 0),
            )
        )

        Mockito.`when`(storeRepository.findActiveStoresByBounds(37.50, 38.00, 127.00, 127.10))
            .thenReturn(
                listOf(
                    insideStore,
                    boundaryStore,
                    outsideStore,
                    inactiveStore,
                    blankAddressStore,
                )
            )

        val result = storeService.getActiveStoresByBounds(37.50, 38.00, 127.00, 127.10)

        assertThat(result).containsExactlyInAnyOrder(insideStore, boundaryStore)
    }

    @Test
    fun `위경도 박스 조회는 잘못된 bounds 입력이면 BAD_REQUEST를 던진다`() {
        assertThatThrownBy {
            storeService.getActiveStoresByBounds(
                minLat = 38.0,
                maxLat = 37.0,
                minLng = 126.0,
                maxLng = 127.0,
            )
        }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.BAD_REQUEST)
    }

    @Test
    fun `위경도 박스 조회는 범위 이탈 좌표 입력이면 BAD_REQUEST를 던진다`() {
        assertThatThrownBy {
            storeService.getActiveStoresByBounds(
                minLat = -91.0,
                maxLat = 37.0,
                minLng = 126.0,
                maxLng = 127.0,
            )
        }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.BAD_REQUEST)
    }

    @Test
    fun `검색은 스토어명 부분일치로 포함되고 필터 규칙을 적용한다`() {
        val matchingStore = createStore(
            isActive = true,
            address = "서울시 동대문구",
            storeName = "Alpha Pub",
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 18, 0) to LocalDateTime.of(2026, 5, 17, 20, 0),
            )
        )
        val inactiveStore = createStore(
            isActive = false,
            address = "서울시 성동구",
            storeName = "Alpha Hidden",
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 18, 0) to LocalDateTime.of(2026, 5, 17, 20, 0),
            )
        )
        val blankAddressStore = createStore(
            isActive = true,
            address = "  ",
            storeName = "Alpha NoAddress",
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 18, 0) to LocalDateTime.of(2026, 5, 17, 20, 0),
            )
        )

        Mockito.`when`(storeRepository.searchActiveStoresByNameOrUniversityContaining("alpha"))
            .thenReturn(listOf(matchingStore, inactiveStore, blankAddressStore))

        val result = storeService.searchActiveStoresByNameOrUniversity(" alpha ")

        assertThat(result).containsExactly(matchingStore)
    }

    @Test
    fun `검색은 학교명 부분일치와 대소문자 무시로 포함된다`() {
        val universityMatchedStore = createStore(
            isActive = true,
            address = "서울시 광진구",
            storeName = "세종 야시장",
            universityName = "Hanyang University",
            slots = listOf(
                LocalDateTime.of(2026, 5, 17, 19, 0) to LocalDateTime.of(2026, 5, 17, 22, 0),
            )
        )

        Mockito.`when`(storeRepository.searchActiveStoresByNameOrUniversityContaining("HANYANG"))
            .thenReturn(listOf(universityMatchedStore))

        val result = storeService.searchActiveStoresByNameOrUniversity("HANYANG")

        assertThat(result).containsExactly(universityMatchedStore)
    }

    @Test
    fun `검색 query가 공백이면 BAD_REQUEST를 던진다`() {
        assertThatThrownBy {
            storeService.searchActiveStoresByNameOrUniversity("   ")
        }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.BAD_REQUEST)
    }

    @Test
    fun `날짜 범위별로 중복 store를 제거하여 카운트한다`() {
        val startDate = LocalDate.of(2026, 5, 17)
        val endDate = LocalDate.of(2026, 5, 24)

        val rangeStart = startDate.atStartOfDay()
        val rangeEndExclusive = endDate.plusDays(1).atStartOfDay()

        val storeA = UUID.randomUUID()
        val storeB = UUID.randomUUID()
        val storeC = UUID.randomUUID()

        Mockito.`when`(storeRepository.findActiveStoreSlotOverlaps(rangeStart, rangeEndExclusive))
            .thenReturn(
                listOf(
                    // A: 17~19 포함
                    StoreTimeSlotOverlapProjection(
                        storeId = storeA,
                        slotStart = LocalDateTime.of(2026, 5, 17, 5, 0),
                        slotEnd = LocalDateTime.of(2026, 5, 19, 21, 0),
                    ),
                    // A의 추가 슬롯(같은 날짜는 중복 카운트 금지)
                    StoreTimeSlotOverlapProjection(
                        storeId = storeA,
                        slotStart = LocalDateTime.of(2026, 5, 18, 10, 0),
                        slotEnd = LocalDateTime.of(2026, 5, 18, 12, 0),
                    ),
                    // B: 19,20 포함
                    StoreTimeSlotOverlapProjection(
                        storeId = storeB,
                        slotStart = LocalDateTime.of(2026, 5, 19, 0, 0),
                        slotEnd = LocalDateTime.of(2026, 5, 20, 1, 0),
                    ),
                    // C: 18만 포함 (종료 19일 00:00은 exclusive)
                    StoreTimeSlotOverlapProjection(
                        storeId = storeC,
                        slotStart = LocalDateTime.of(2026, 5, 18, 10, 0),
                        slotEnd = LocalDateTime.of(2026, 5, 19, 0, 0),
                    ),
                )
            )

        val result = storeService.getStoreCountsByDateRange(startDate, endDate)

        assertThat(result).containsEntry(LocalDate.of(2026, 5, 17), 1)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 18), 2)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 19), 2)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 20), 1)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 21), 0)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 22), 0)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 23), 0)
        assertThat(result).containsEntry(LocalDate.of(2026, 5, 24), 0)
    }

    @Test
    fun `startDate가 endDate보다 늦으면 BAD_REQUEST를 던진다`() {
        assertThatThrownBy {
            storeService.getStoreCountsByDateRange(
                startDate = LocalDate.of(2026, 5, 18),
                endDate = LocalDate.of(2026, 5, 17),
            )
        }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.BAD_REQUEST)
    }

    private fun createStore(
        isActive: Boolean,
        address: String,
        latitude: Double = 37.1,
        longitude: Double = 127.1,
        storeName: String = "테스트 주점",
        universityName: String = "테스트대학교",
        slots: List<Pair<LocalDateTime, LocalDateTime>>,
    ): Store {
        val host = User(
            id = UUID.randomUUID(),
            kakaoId = 1L,
            nickname = "host",
        )
        val university = University(
            id = UUID.randomUUID(),
            name = universityName,
            latitude = 37.0,
            longitude = 127.0,
        )
        val venue = Venue(
            id = UUID.randomUUID(),
            latitude = latitude,
            longitude = longitude,
            address = address,
            name = "테스트 장소",
            isPartner = false,
            university = university,
        )
        val store = Store(
            id = UUID.randomUUID(),
            name = storeName,
            description = "desc",
            hostContact = "010-0000-0000",
            type = StoreType.FESTIVAL,
            host = host,
            venue = venue,
            isActive = isActive,
            mainImageUrls = mutableListOf("https://example.com/main.jpg"),
        )

        slots.forEach { (start, end) ->
            store.timeSlots += StoreTimeSlot(
                id = UUID.randomUUID(),
                store = store,
                startTime = start,
                endTime = end,
            )
        }

        return store
    }
}
