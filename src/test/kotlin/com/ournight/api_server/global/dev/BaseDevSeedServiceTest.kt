package com.ournight.api_server.global.dev

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.university.model.University
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class BaseDevSeedServiceTest {
    private lateinit var universityDevSeedService: UniversityDevSeedService
    private lateinit var venueRepository: VenueRepository
    private lateinit var userRepository: UserRepository
    private lateinit var storeRepository: StoreRepository
    private lateinit var storeTimeSlotRepository: StoreTimeSlotRepository
    private lateinit var baseDevSeedService: BaseDevSeedService

    private val usersByKakao = mutableMapOf<Long, User>()
    private val venuesByNameAddress = mutableMapOf<Pair<String, String>, Venue>()
    private val storesByHostAndName = mutableMapOf<Pair<UUID, String>, Store>()
    private val slotsByStoreAndTime = mutableMapOf<Triple<UUID, java.time.LocalDateTime, java.time.LocalDateTime>, com.ournight.api_server.domain.store.model.StoreTimeSlot>()

    @BeforeEach
    fun setUp() {
        universityDevSeedService = Mockito.mock(UniversityDevSeedService::class.java)
        venueRepository = Mockito.mock(VenueRepository::class.java)
        userRepository = Mockito.mock(UserRepository::class.java)
        storeRepository = Mockito.mock(StoreRepository::class.java)
        storeTimeSlotRepository = Mockito.mock(StoreTimeSlotRepository::class.java)

        val universities = listOf(
            University(id = UUID.randomUUID(), name = "한양대학교", latitude = 37.55383, longitude = 127.04000),
            University(id = UUID.randomUUID(), name = "홍익대학교", latitude = 37.55038, longitude = 126.92577),
            University(id = UUID.randomUUID(), name = "세종대학교", latitude = 37.55080, longitude = 127.07423),
        )
        Mockito.`when`(universityDevSeedService.seed())
            .thenReturn(
                UniversitySeedStats(
                    universitiesByName = universities.associateBy { it.name },
                    createdCount = 0,
                    reusedCount = 3,
                )
            )

        Mockito.`when`(userRepository.findByKakaoId(Mockito.anyLong()))
            .thenAnswer { inv -> usersByKakao[inv.getArgument(0)] }
        Mockito.`when`(userRepository.save(Mockito.any(User::class.java)))
            .thenAnswer { inv ->
                val src = inv.getArgument<User>(0)
                val saved = if (src.id == null) {
                    User(
                        id = UUID.randomUUID(),
                        kakaoId = src.kakaoId,
                        nickname = src.nickname,
                        role = src.role,
                        authType = src.authType,
                    )
                } else {
                    src
                }
                saved.kakaoId?.let { usersByKakao[it] = saved }
                saved
            }

        Mockito.`when`(venueRepository.findByNameAndAddress(anyString(), anyString()))
            .thenAnswer { inv -> venuesByNameAddress[inv.getArgument<String>(0) to inv.getArgument(1)] }
        Mockito.`when`(venueRepository.save(Mockito.any(Venue::class.java)))
            .thenAnswer { inv ->
                val src = inv.getArgument<Venue>(0)
                val saved = if (src.id == null) {
                    Venue(
                        id = UUID.randomUUID(),
                        latitude = src.latitude,
                        longitude = src.longitude,
                        address = src.address,
                        name = src.name,
                        isPartner = src.isPartner,
                        detailLocation = src.detailLocation,
                        university = src.university,
                    )
                } else {
                    src
                }
                venuesByNameAddress[saved.name to saved.address] = saved
                saved
            }

        Mockito.`when`(storeRepository.findByHostAndName(anyUser(), anyString()))
            .thenAnswer { inv ->
                val host = inv.getArgument<User>(0)
                val name = inv.getArgument<String>(1)
                val hostId = host.id ?: return@thenAnswer null
                storesByHostAndName[hostId to name]
            }
        Mockito.`when`(storeRepository.save(Mockito.any(Store::class.java)))
            .thenAnswer { inv ->
                val src = inv.getArgument<Store>(0)
                val saved = if (src.id == null) {
                    Store(
                        id = UUID.randomUUID(),
                        name = src.name,
                        description = src.description,
                        hostContact = src.hostContact,
                        type = src.type,
                        host = src.host,
                        venue = src.venue,
                        bankName = src.bankName,
                        accountNumber = src.accountNumber,
                        entranceFee = src.entranceFee,
                        isActive = src.isActive,
                        timeLimit = src.timeLimit,
                        timeSlots = src.timeSlots,
                        mainImageUrls = src.mainImageUrls,
                        notices = src.notices,
                        createdAt = src.createdAt,
                    )
                } else {
                    src
                }
                val hostId = saved.host.id ?: error("host id is null")
                storesByHostAndName[hostId to saved.name] = saved
                saved
            }

        Mockito.`when`(
            storeTimeSlotRepository.findByStore_IdAndStartTimeAndEndTime(
                anyUuid(),
                anyDateTime(),
                anyDateTime(),
            )
        )
            .thenAnswer { inv ->
                val storeId = inv.getArgument<UUID>(0)
                val start = inv.getArgument<java.time.LocalDateTime>(1)
                val end = inv.getArgument<java.time.LocalDateTime>(2)
                slotsByStoreAndTime[Triple(storeId, start, end)]
            }
        Mockito.`when`(storeTimeSlotRepository.save(Mockito.any(com.ournight.api_server.domain.store.model.StoreTimeSlot::class.java)))
            .thenAnswer { inv ->
                val src = inv.getArgument<com.ournight.api_server.domain.store.model.StoreTimeSlot>(0)
                val saved = if (src.id == null) {
                    com.ournight.api_server.domain.store.model.StoreTimeSlot(
                        id = UUID.randomUUID(),
                        store = src.store,
                        startTime = src.startTime,
                        endTime = src.endTime,
                        hasWaiting = src.hasWaiting,
                    )
                } else {
                    src
                }
                val storeId = saved.store.id ?: error("store id is null")
                slotsByStoreAndTime[Triple(storeId, saved.startTime, saved.endTime)] = saved
                saved
            }

        val fixedClock = Clock.fixed(Instant.parse("2026-05-17T00:00:00Z"), ZoneId.of("Asia/Seoul"))
        baseDevSeedService = BaseDevSeedService(
            universityDevSeedService = universityDevSeedService,
            venueRepository = venueRepository,
            userRepository = userRepository,
            storeRepository = storeRepository,
            storeTimeSlotRepository = storeTimeSlotRepository,
            clock = fixedClock,
        )
    }

    @Test
    fun `base seed는 재실행 시 중복 생성하지 않는다`() {
        val first = baseDevSeedService.seed()
        val second = baseDevSeedService.seed()

        assertThat(first.createdCount).isGreaterThan(0)
        assertThat(first.details["venueCreated"]).isEqualTo(70)
        assertThat(first.details["storeCreated"]).isEqualTo(70)
        assertThat(first.details["slotCreated"]).isEqualTo(140)

        assertThat(second.createdCount).isEqualTo(0)
        assertThat(second.details["venueCreated"]).isEqualTo(0)
        assertThat(second.details["storeCreated"]).isEqualTo(0)
        assertThat(second.details["slotCreated"]).isEqualTo(0)
        assertThat(second.reusedCount).isGreaterThan(0)
    }

    private fun anyUser(): User = Mockito.any(User::class.java) ?: User(kakaoId = -1, nickname = "dummy")
    private fun anyString(): String = Mockito.anyString() ?: ""
    private fun anyUuid(): UUID = Mockito.any(UUID::class.java) ?: UUID.randomUUID()
    private fun anyDateTime(): LocalDateTime = Mockito.any(LocalDateTime::class.java) ?: LocalDateTime.MIN
}
