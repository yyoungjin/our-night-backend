package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.domain.store.application.StoreMenuService
import com.ournight.api_server.domain.store.application.StoreScrapService
import com.ournight.api_server.domain.store.application.StoreService
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.university.model.University
import com.ournight.api_server.domain.user.model.CustomUserDetails
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.GlobalExceptionHandler
import com.ournight.api_server.global.error.exception.BusinessException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class CustomerStoreControllerByDateTest {

    private lateinit var mockMvc: MockMvc
    private lateinit var storeService: StoreService
    private lateinit var storeMenuService: StoreMenuService
    private lateinit var storeScrapService: StoreScrapService

    @BeforeEach
    fun setUp() {
        storeService = Mockito.mock(StoreService::class.java)
        storeMenuService = Mockito.mock(StoreMenuService::class.java)
        storeScrapService = Mockito.mock(StoreScrapService::class.java)
        val controller = CustomerStoreController(storeService, storeMenuService, storeScrapService)
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build()
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `date 파라미터가 유효하면 응답 필드를 내려준다`() {
        val storeId = UUID.randomUUID()
        val slotId1 = UUID.randomUUID()
        val slotId2 = UUID.randomUUID()
        val universityId = UUID.randomUUID()

        val store = createStore(
            storeId = storeId,
            universityId = universityId,
            slot1Id = slotId1,
            slot2Id = slotId2,
        )

        Mockito.`when`(storeService.getActiveStoresByDate(LocalDate.of(2026, 5, 17)))
            .thenReturn(listOf(store))
        Mockito.`when`(storeScrapService.findScrappedStoreIds(null, listOf(storeId)))
            .thenReturn(emptySet())

        mockMvc.perform(
            get("/api/customer/stores/by-date")
                .param("date", "2026-05-17")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(storeId.toString()))
            .andExpect(jsonPath("$[0].name").value("테스트 주점"))
            .andExpect(jsonPath("$[0].imageUrl").value("https://example.com/main.jpg"))
            .andExpect(jsonPath("$[0].type").value("FESTIVAL"))
            .andExpect(jsonPath("$[0].address").value("서울시 동대문구"))
            .andExpect(jsonPath("$[0].universityId").value(universityId.toString()))
            .andExpect(jsonPath("$[0].universityName").value("테스트대학교"))
            .andExpect(jsonPath("$[0].isScrapped").value(false))
            .andExpect(jsonPath("$[0].timeSlots.length()").value(2))
            .andExpect(jsonPath("$[0].timeSlots[0].slotId").value(slotId2.toString()))
            .andExpect(jsonPath("$[0].timeSlots[1].slotId").value(slotId1.toString()))
    }

    @Test
    fun `date 파라미터 포맷이 잘못되면 400을 반환한다`() {
        mockMvc.perform(
            get("/api/customer/stores/by-date")
                .param("date", "2026/05/17")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `위경도 박스 파라미터가 유효하면 응답 필드를 내려준다`() {
        val storeId = UUID.randomUUID()
        val slotId1 = UUID.randomUUID()
        val slotId2 = UUID.randomUUID()

        val store = createStore(
            storeId = storeId,
            universityId = UUID.randomUUID(),
            slot1Id = slotId1,
            slot2Id = slotId2,
            venueLatitude = 37.55383,
            venueLongitude = 127.04000,
        )

        Mockito.`when`(
            storeService.getActiveStoresByBounds(
                37.50,
                37.70,
                127.00,
                127.10,
            )
        )
            .thenReturn(listOf(store))
        Mockito.`when`(storeScrapService.findScrappedStoreIds(null, listOf(storeId)))
            .thenReturn(emptySet())

        mockMvc.perform(
            get("/api/customer/stores/by-bounds")
                .param("minLat", "37.50")
                .param("maxLat", "37.70")
                .param("minLng", "127.00")
                .param("maxLng", "127.10")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(storeId.toString()))
            .andExpect(jsonPath("$[0].name").value("테스트 주점"))
            .andExpect(jsonPath("$[0].imageUrl").value("https://example.com/main.jpg"))
            .andExpect(jsonPath("$[0].type").value("FESTIVAL"))
            .andExpect(jsonPath("$[0].address").value("서울시 동대문구"))
            .andExpect(jsonPath("$[0].latitude").value(37.55383))
            .andExpect(jsonPath("$[0].longitude").value(127.04))
            .andExpect(jsonPath("$[0].isScrapped").value(false))
            .andExpect(jsonPath("$[0].timeSlots.length()").value(2))
            .andExpect(jsonPath("$[0].timeSlots[0].slotId").value(slotId2.toString()))
            .andExpect(jsonPath("$[0].timeSlots[1].slotId").value(slotId1.toString()))
    }

    @Test
    fun `위경도 박스 파라미터 포맷이 잘못되면 400을 반환한다`() {
        mockMvc.perform(
            get("/api/customer/stores/by-bounds")
                .param("minLat", "abc")
                .param("maxLat", "37.70")
                .param("minLng", "127.00")
                .param("maxLng", "127.10")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `위경도 박스 API에서 잘못된 bounds는 400을 반환한다`() {
        Mockito.`when`(
            storeService.getActiveStoresByBounds(
                38.0,
                37.0,
                127.0,
                128.0,
            )
        )
            .thenThrow(BusinessException(ErrorCode.BAD_REQUEST, message = "minLat must be less than or equal to maxLat"))

        val controller = CustomerStoreController(storeService, storeMenuService, storeScrapService)
        val mockMvcWithAdvice = MockMvcBuilders
            .standaloneSetup(controller)
            .setControllerAdvice(GlobalExceptionHandler())
            .build()

        mockMvcWithAdvice.perform(
            get("/api/customer/stores/by-bounds")
                .param("minLat", "38.0")
                .param("maxLat", "37.0")
                .param("minLng", "127.0")
                .param("maxLng", "128.0")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("COMMON_002"))
            .andExpect(jsonPath("$.message").value("minLat must be less than or equal to maxLat"))
    }

    @Test
    fun `검색 query가 유효하면 by-bounds 구조 응답을 내려준다`() {
        val storeId = UUID.randomUUID()
        val slotId1 = UUID.randomUUID()
        val slotId2 = UUID.randomUUID()

        val store = createStore(
            storeId = storeId,
            universityId = UUID.randomUUID(),
            slot1Id = slotId1,
            slot2Id = slotId2,
            venueLatitude = 37.5566087,
            venueLongitude = 127.0466647,
        )

        Mockito.`when`(storeService.searchActiveStoresByNameOrUniversity("한양"))
            .thenReturn(listOf(store))
        Mockito.`when`(storeScrapService.findScrappedStoreIds(null, listOf(storeId)))
            .thenReturn(emptySet())

        mockMvc.perform(
            get("/api/customer/stores/by-search")
                .param("query", "한양")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(storeId.toString()))
            .andExpect(jsonPath("$[0].name").value("테스트 주점"))
            .andExpect(jsonPath("$[0].imageUrl").value("https://example.com/main.jpg"))
            .andExpect(jsonPath("$[0].type").value("FESTIVAL"))
            .andExpect(jsonPath("$[0].address").value("서울시 동대문구"))
            .andExpect(jsonPath("$[0].latitude").value(37.5566087))
            .andExpect(jsonPath("$[0].longitude").value(127.0466647))
            .andExpect(jsonPath("$[0].isScrapped").value(false))
            .andExpect(jsonPath("$[0].timeSlots.length()").value(2))
            .andExpect(jsonPath("$[0].timeSlots[0].slotId").value(slotId2.toString()))
            .andExpect(jsonPath("$[0].timeSlots[1].slotId").value(slotId1.toString()))
    }

    @Test
    fun `로그인 사용자가 있으면 스크랩된 스토어는 isScrapped true를 반환한다`() {
        val userId = UUID.randomUUID()
        val storeId1 = UUID.randomUUID()
        val storeId2 = UUID.randomUUID()
        val slotId1 = UUID.randomUUID()
        val slotId2 = UUID.randomUUID()

        val store1 = createStore(
            storeId = storeId1,
            universityId = UUID.randomUUID(),
            slot1Id = slotId1,
            slot2Id = slotId2,
        )
        val store2 = createStore(
            storeId = storeId2,
            universityId = UUID.randomUUID(),
            slot1Id = UUID.randomUUID(),
            slot2Id = UUID.randomUUID(),
        )

        Mockito.`when`(storeService.searchActiveStoresByNameOrUniversity("한양"))
            .thenReturn(listOf(store1, store2))
        Mockito.`when`(storeScrapService.findScrappedStoreIds(userId, listOf(storeId1, storeId2)))
            .thenReturn(setOf(storeId2))

        val user = User(
            id = userId,
            kakaoId = 111L,
            nickname = "tester",
        )
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            CustomUserDetails(user),
            null,
            emptyList(),
        )

        mockMvc.perform(
            get("/api/customer/stores/by-search")
                .param("query", "한양")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(storeId1.toString()))
            .andExpect(jsonPath("$[0].isScrapped").value(false))
            .andExpect(jsonPath("$[1].id").value(storeId2.toString()))
            .andExpect(jsonPath("$[1].isScrapped").value(true))
    }

    @Test
    fun `검색 query가 공백이면 400을 반환한다`() {
        val controller = CustomerStoreController(storeService, storeMenuService, storeScrapService)
        val mockMvcWithAdvice = MockMvcBuilders
            .standaloneSetup(controller)
            .setControllerAdvice(GlobalExceptionHandler())
            .build()

        mockMvcWithAdvice.perform(
            get("/api/customer/stores/by-search")
                .param("query", "   ")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("COMMON_002"))
            .andExpect(jsonPath("$.message").value("query must not be blank"))
    }

    @Test
    fun `날짜 범위 카운트 API는 날짜별 맵을 반환한다`() {
        Mockito.`when`(
            storeService.getStoreCountsByDateRange(
                LocalDate.of(2026, 5, 17),
                LocalDate.of(2026, 5, 19),
            )
        )
            .thenReturn(
                linkedMapOf(
                    LocalDate.of(2026, 5, 17) to 1,
                    LocalDate.of(2026, 5, 18) to 2,
                    LocalDate.of(2026, 5, 19) to 2,
                )
            )

        mockMvc.perform(
            get("/api/customer/stores/count-by-date-range")
                .param("startDate", "2026-05-17")
                .param("endDate", "2026-05-19")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.startDate").value("2026-05-17"))
            .andExpect(jsonPath("$.endDate").value("2026-05-19"))
            .andExpect(jsonPath("$.counts['2026-05-17']").value(1))
            .andExpect(jsonPath("$.counts['2026-05-18']").value(2))
            .andExpect(jsonPath("$.counts['2026-05-19']").value(2))
    }

    @Test
    fun `날짜 범위 카운트 API에서 startDate가 endDate보다 늦으면 400을 반환한다`() {
        Mockito.`when`(
            storeService.getStoreCountsByDateRange(
                LocalDate.of(2026, 5, 19),
                LocalDate.of(2026, 5, 17),
            )
        )
            .thenThrow(BusinessException(ErrorCode.BAD_REQUEST, message = "startDate must be on or before endDate"))

        val controller = CustomerStoreController(storeService, storeMenuService, storeScrapService)
        val mockMvcWithAdvice = MockMvcBuilders
            .standaloneSetup(controller)
            .setControllerAdvice(GlobalExceptionHandler())
            .build()

        mockMvcWithAdvice.perform(
            get("/api/customer/stores/count-by-date-range")
                .param("startDate", "2026-05-19")
                .param("endDate", "2026-05-17")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("COMMON_002"))
            .andExpect(jsonPath("$.message").value("startDate must be on or before endDate"))
    }

    @Test
    fun `날짜 범위 카운트 API에서 날짜 포맷이 잘못되면 400을 반환한다`() {
        mockMvc.perform(
            get("/api/customer/stores/count-by-date-range")
                .param("startDate", "2026/05/17")
                .param("endDate", "2026-05-19")
        )
            .andExpect(status().isBadRequest)
    }

    private fun createStore(
        storeId: UUID,
        universityId: UUID,
        slot1Id: UUID,
        slot2Id: UUID,
        venueLatitude: Double = 37.1,
        venueLongitude: Double = 127.1,
    ): Store {
        val host = User(
            id = UUID.randomUUID(),
            kakaoId = 1L,
            nickname = "host",
        )
        val university = University(
            id = universityId,
            name = "테스트대학교",
            latitude = 37.0,
            longitude = 127.0,
        )
        val venue = Venue(
            id = UUID.randomUUID(),
            latitude = venueLatitude,
            longitude = venueLongitude,
            address = "서울시 동대문구",
            name = "테스트 장소",
            isPartner = false,
            university = university,
        )

        val store = Store(
            id = storeId,
            name = "테스트 주점",
            description = "설명",
            hostContact = "010-0000-0000",
            type = StoreType.FESTIVAL,
            host = host,
            venue = venue,
            isActive = true,
            mainImageUrls = mutableListOf("https://example.com/main.jpg"),
        )

        // 정렬 검증을 위해 일부러 역순으로 주입
        store.timeSlots += StoreTimeSlot(
            id = slot1Id,
            store = store,
            startTime = LocalDateTime.of(2026, 5, 17, 20, 0, 0),
            endTime = LocalDateTime.of(2026, 5, 17, 22, 0, 0),
        )
        store.timeSlots += StoreTimeSlot(
            id = slot2Id,
            store = store,
            startTime = LocalDateTime.of(2026, 5, 17, 18, 0, 0),
            endTime = LocalDateTime.of(2026, 5, 17, 19, 0, 0),
        )

        return store
    }
}
