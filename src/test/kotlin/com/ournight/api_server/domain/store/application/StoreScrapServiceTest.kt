package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreScrap
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreScrapRepository
import com.ournight.api_server.domain.university.model.University
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID

class StoreScrapServiceTest {
    private lateinit var storeScrapRepository: StoreScrapRepository
    private lateinit var storeRepository: StoreRepository
    private lateinit var userRepository: UserRepository
    private lateinit var storeScrapService: StoreScrapService

    @BeforeEach
    fun setUp() {
        storeScrapRepository = Mockito.mock(StoreScrapRepository::class.java)
        storeRepository = Mockito.mock(StoreRepository::class.java)
        userRepository = Mockito.mock(UserRepository::class.java)
        storeScrapService = StoreScrapService(storeScrapRepository, storeRepository, userRepository)
    }

    @Test
    fun `스크랩은 이미 존재하면 멱등 성공한다`() {
        val userId = UUID.randomUUID()
        val storeId = UUID.randomUUID()
        val user = User(id = userId, kakaoId = 10L, nickname = "tester")
        val store = createStore(id = storeId, isActive = true)
        val existing = StoreScrap(user = user, store = store)

        Mockito.`when`(storeScrapRepository.findByUserIdAndStoreId(userId, storeId))
            .thenReturn(existing)

        storeScrapService.scrapStore(userId, storeId)

        Mockito.verify(storeScrapRepository, Mockito.never()).save(any(StoreScrap::class.java))
    }

    @Test
    fun `비활성 스토어는 스크랩할 수 없다`() {
        val userId = UUID.randomUUID()
        val storeId = UUID.randomUUID()

        Mockito.`when`(storeScrapRepository.findByUserIdAndStoreId(userId, storeId))
            .thenReturn(null)
        Mockito.`when`(storeRepository.findById(storeId))
            .thenReturn(Optional.of(createStore(id = storeId, isActive = false)))

        assertThatThrownBy { storeScrapService.scrapStore(userId, storeId) }
            .isInstanceOf(BusinessException::class.java)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.STORE_NOT_FOUND)
    }

    @Test
    fun `스크랩 취소는 존재하지 않아도 멱등 성공한다`() {
        val userId = UUID.randomUUID()
        val storeId = UUID.randomUUID()

        storeScrapService.unscrapStore(userId, storeId)

        Mockito.verify(storeScrapRepository).deleteByUserIdAndStoreId(userId, storeId)
    }

    @Test
    fun `내 스크랩 목록은 CustomerStoreByDateResponse로 매핑된다`() {
        val userId = UUID.randomUUID()
        val storeId = UUID.randomUUID()
        val slotId1 = UUID.randomUUID()
        val slotId2 = UUID.randomUUID()
        val user = User(id = userId, kakaoId = 11L, nickname = "tester")
        val university = University(
            id = UUID.randomUUID(),
            name = "테스트대학교",
            latitude = 37.0,
            longitude = 127.0,
        )
        val venue = Venue(
            id = UUID.randomUUID(),
            name = "테스트장소",
            latitude = 37.55,
            longitude = 127.04,
            address = "서울시 동대문구",
            university = university,
        )
        val store = createStore(id = storeId, isActive = true, venue = venue)
        store.mainImageUrls = mutableListOf("https://example.com/main.jpg")
        store.timeSlots = mutableListOf(
            StoreTimeSlot(
                id = slotId1,
                store = store,
                startTime = LocalDateTime.of(2026, 5, 17, 20, 0),
                endTime = LocalDateTime.of(2026, 5, 17, 22, 0),
                hasWaiting = false,
            ),
            StoreTimeSlot(
                id = slotId2,
                store = store,
                startTime = LocalDateTime.of(2026, 5, 17, 18, 0),
                endTime = LocalDateTime.of(2026, 5, 17, 19, 0),
                hasWaiting = true,
            ),
        )

        Mockito.`when`(storeScrapRepository.findActiveScrapsByUserIdWithStore(userId))
            .thenReturn(listOf(StoreScrap(user = user, store = store)))

        val result = storeScrapService.getMyScrappedStores(userId)

        assertThat(result).hasSize(1)
        assertThat(result[0].id).isEqualTo(storeId)
        assertThat(result[0].imageUrl).isEqualTo("https://example.com/main.jpg")
        assertThat(result[0].address).isEqualTo("서울시 동대문구")
        assertThat(result[0].universityName).isEqualTo("테스트대학교")
        assertThat(result[0].isScrapped).isTrue()
        assertThat(result[0].timeSlots.map { it.slotId }).containsExactly(slotId2, slotId1)
    }

    @Test
    fun `userId가 없으면 스크랩 조회 결과는 빈 집합이다`() {
        val result = storeScrapService.findScrappedStoreIds(null, listOf(UUID.randomUUID()))
        assertThat(result).isEmpty()
        Mockito.verifyNoInteractions(storeScrapRepository)
    }

    @Test
    fun `storeIds가 비어있으면 스크랩 조회 결과는 빈 집합이다`() {
        val result = storeScrapService.findScrappedStoreIds(UUID.randomUUID(), emptyList())
        assertThat(result).isEmpty()
        Mockito.verifyNoInteractions(storeScrapRepository)
    }

    @Test
    fun `userId와 storeIds가 있으면 스크랩된 store id 집합을 반환한다`() {
        val userId = UUID.randomUUID()
        val storeId1 = UUID.randomUUID()
        val storeId2 = UUID.randomUUID()
        val storeId3 = UUID.randomUUID()

        Mockito.`when`(
            storeScrapRepository.findScrappedStoreIdsByUserIdAndStoreIds(
                userId,
                listOf(storeId1, storeId2, storeId3),
            )
        ).thenReturn(listOf(storeId2, storeId3))

        val result = storeScrapService.findScrappedStoreIds(userId, listOf(storeId1, storeId2, storeId3))

        assertThat(result).containsExactlyInAnyOrder(storeId2, storeId3)
    }

    private fun createStore(
        id: UUID,
        isActive: Boolean,
        venue: Venue = Venue(
            id = UUID.randomUUID(),
            name = "테스트장소",
            latitude = 37.55,
            longitude = 127.04,
            address = "서울시 동대문구",
        ),
    ): Store {
        return Store(
            id = id,
            name = "테스트 주점",
            description = "설명",
            hostContact = "010-0000-0000",
            type = StoreType.FESTIVAL,
            host = User(id = UUID.randomUUID(), kakaoId = 12L, nickname = "host"),
            venue = venue,
            isActive = isActive,
        )
    }
}
