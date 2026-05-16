package com.ournight.api_server.global.dev

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.model.UserRole
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueRepository
import jakarta.transaction.Transactional
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

data class BaseDevSeedSummary(
    val createdCount: Int,
    val reusedCount: Int,
    val details: Map<String, Int>,
)

@Service
class BaseDevSeedService(
    private val universityDevSeedService: UniversityDevSeedService,
    private val venueRepository: VenueRepository,
    private val userRepository: UserRepository,
    private val storeRepository: StoreRepository,
    private val storeTimeSlotRepository: StoreTimeSlotRepository,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(BaseDevSeedService::class.java)

    @Transactional
    fun seed(): BaseDevSeedSummary {
        var createdCount = 0
        var reusedCount = 0
        val details = linkedMapOf<String, Int>()

        val universityStats = universityDevSeedService.seed()
        createdCount += universityStats.createdCount
        reusedCount += universityStats.reusedCount
        details["universityCreated"] = universityStats.createdCount
        details["universityReused"] = universityStats.reusedCount

        val hostUpsert = upsertSeedHost()
        if (hostUpsert.created) createdCount++ else reusedCount++
        details["hostCreated"] = if (hostUpsert.created) 1 else 0
        details["hostReused"] = if (hostUpsert.created) 0 else 1

        val universities = universityStats.universitiesByName
        val venueTemplates = listOf(
            VenueTemplate(
                name = "한양대 메인광장",
                address = "서울 성동구 왕십리로 222 한양대학교 메인광장",
                latitude = 37.55383,
                longitude = 127.04000,
                universityName = "한양대학교",
            ),
            VenueTemplate(
                name = "홍대 정문 앞",
                address = "서울 마포구 와우산로 94 홍익대학교 정문",
                latitude = 37.55038,
                longitude = 126.92577,
                universityName = "홍익대학교",
            ),
            VenueTemplate(
                name = "세종대 대운동장",
                address = "서울 광진구 능동로 209 세종대학교 대운동장",
                latitude = 37.55080,
                longitude = 127.07423,
                universityName = "세종대학교",
            ),
        )

        val venuesByKey = linkedMapOf<String, Venue>()
        var venueCreated = 0
        var venueReused = 0
        venueTemplates.forEach { template ->
            val upsert = upsertVenue(template, universities)
            venuesByKey[template.key] = upsert.entity
            if (upsert.created) venueCreated++ else venueReused++
        }
        createdCount += venueCreated
        reusedCount += venueReused
        details["venueCreated"] = venueCreated
        details["venueReused"] = venueReused

        val today = LocalDate.now(clock)
        val storeTemplates = listOf(
            StoreTemplate(
                name = "BASE 한양 주점",
                description = "Base seed - 다일자 운영 샘플",
                venueKey = "hanyang-main",
                type = StoreType.FESTIVAL,
                isActive = true,
                slots = listOf(
                    SlotTemplate(today.atTime(17, 0), today.plusDays(2).atTime(21, 0)),
                    SlotTemplate(today.plusDays(1).atTime(10, 0), today.plusDays(1).atTime(12, 0)),
                ),
            ),
            StoreTemplate(
                name = "BASE 홍대 주점",
                description = "Base seed - 자정 경계 샘플",
                venueKey = "hongik-front",
                type = StoreType.FESTIVAL,
                isActive = true,
                slots = listOf(
                    SlotTemplate(today.plusDays(2).atTime(0, 0), today.plusDays(3).atTime(1, 0)),
                ),
            ),
            StoreTemplate(
                name = "BASE 세종 야간주점",
                description = "Base seed - 야간 운영 샘플",
                venueKey = "sejong-field",
                type = StoreType.RENTAL,
                isActive = true,
                slots = listOf(
                    SlotTemplate(today.plusDays(1).atTime(20, 0), today.plusDays(2).atTime(2, 0)),
                ),
            ),
        )

        var storeCreated = 0
        var storeReused = 0
        var slotCreated = 0
        var slotReused = 0

        storeTemplates.forEach { template ->
            val venue = venuesByKey[template.venueKey] ?: error("venue not found: ${template.venueKey}")
            val storeUpsert = upsertStore(hostUpsert.entity, venue, template)
            if (storeUpsert.created) storeCreated++ else storeReused++

            template.slots.forEach { slotTemplate ->
                val slotUpsert = upsertTimeSlot(storeUpsert.entity, slotTemplate)
                if (slotUpsert.created) slotCreated++ else slotReused++
            }
        }

        createdCount += storeCreated + slotCreated
        reusedCount += storeReused + slotReused
        details["storeCreated"] = storeCreated
        details["storeReused"] = storeReused
        details["slotCreated"] = slotCreated
        details["slotReused"] = slotReused

        log.info(
            "[BaseDevSeedService] seed completed. created={}, reused={}, details={}",
            createdCount,
            reusedCount,
            details,
        )

        return BaseDevSeedSummary(
            createdCount = createdCount,
            reusedCount = reusedCount,
            details = details,
        )
    }

    private fun upsertSeedHost(): UpsertResult<User> {
        val existing = userRepository.findByKakaoId(BASE_HOST_KAKAO_ID)
        if (existing != null) {
            existing.nickname = BASE_HOST_NICKNAME
            val saved = userRepository.save(existing)
            return UpsertResult(entity = saved, created = false)
        }

        val created = userRepository.save(
            User(
                kakaoId = BASE_HOST_KAKAO_ID,
                nickname = BASE_HOST_NICKNAME,
                role = UserRole.USER,
            )
        )
        return UpsertResult(entity = created, created = true)
    }

    private fun upsertVenue(template: VenueTemplate, universities: Map<String, com.ournight.api_server.domain.university.model.University>): UpsertResult<Venue> {
        val university = universities[template.universityName]
            ?: error("university not found for ${template.universityName}")
        val existing = venueRepository.findByNameAndAddress(template.name, template.address)

        if (existing != null) {
            existing.latitude = template.latitude
            existing.longitude = template.longitude
            existing.university = university
            existing.isPartner = false
            existing.detailLocation = template.detailLocation
            val updated = venueRepository.save(existing)
            return UpsertResult(entity = updated, created = false)
        }

        val created = venueRepository.save(
            Venue(
                name = template.name,
                address = template.address,
                latitude = template.latitude,
                longitude = template.longitude,
                isPartner = false,
                detailLocation = template.detailLocation,
                university = university,
            )
        )
        return UpsertResult(entity = created, created = true)
    }

    private fun upsertStore(host: User, venue: Venue, template: StoreTemplate): UpsertResult<Store> {
        val existing = storeRepository.findByHostAndName(host, template.name)
        if (existing != null) {
            existing.description = template.description
            existing.type = template.type
            existing.isActive = template.isActive
            existing.venue = venue
            existing.hostContact = BASE_HOST_CONTACT
            existing.bankName = BASE_BANK_NAME
            existing.accountNumber = BASE_ACCOUNT_NUMBER
            existing.timeLimit = BASE_TIME_LIMIT
            val updated = storeRepository.save(existing)
            return UpsertResult(entity = updated, created = false)
        }

        val created = storeRepository.save(
            Store(
                name = template.name,
                description = template.description,
                type = template.type,
                host = host,
                venue = venue,
                isActive = template.isActive,
                hostContact = BASE_HOST_CONTACT,
                bankName = BASE_BANK_NAME,
                accountNumber = BASE_ACCOUNT_NUMBER,
                timeLimit = BASE_TIME_LIMIT,
            )
        )
        return UpsertResult(entity = created, created = true)
    }

    private fun upsertTimeSlot(store: Store, template: SlotTemplate): UpsertResult<StoreTimeSlot> {
        val storeId = store.id ?: error("store id is null")
        val existing = storeTimeSlotRepository.findByStore_IdAndStartTimeAndEndTime(
            storeId = storeId,
            startTime = template.startTime,
            endTime = template.endTime,
        )

        if (existing != null) {
            return UpsertResult(entity = existing, created = false)
        }

        val created = storeTimeSlotRepository.save(
            StoreTimeSlot(
                store = store,
                startTime = template.startTime,
                endTime = template.endTime,
                hasWaiting = false,
            )
        )
        return UpsertResult(entity = created, created = true)
    }

    private data class VenueTemplate(
        val name: String,
        val address: String,
        val latitude: Double,
        val longitude: Double,
        val universityName: String,
        val detailLocation: String? = null,
    ) {
        val key: String = when (universityName) {
            "한양대학교" -> "hanyang-main"
            "홍익대학교" -> "hongik-front"
            "세종대학교" -> "sejong-field"
            else -> "$universityName-$name"
        }
    }

    private data class StoreTemplate(
        val name: String,
        val description: String,
        val venueKey: String,
        val type: StoreType,
        val isActive: Boolean,
        val slots: List<SlotTemplate>,
    )

    private data class SlotTemplate(
        val startTime: LocalDateTime,
        val endTime: LocalDateTime,
    )

    private data class UpsertResult<T>(
        val entity: T,
        val created: Boolean,
    )

    companion object {
        private const val BASE_HOST_KAKAO_ID = 888000111L
        private const val BASE_HOST_NICKNAME = "BASE_SEED_HOST"
        private const val BASE_HOST_CONTACT = "010-0000-0000"
        private const val BASE_BANK_NAME = "카카오뱅크"
        private const val BASE_ACCOUNT_NUMBER = "3333-01-0000000"
        private const val BASE_TIME_LIMIT = 120
    }
}
