package com.ournight.api_server.global.init

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.model.UserRole
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueRepository
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID
import kotlin.time.Instant

@Component
@Profile("dev") // dev 프로필일 때만 실행
class DataInitializer(
    private val userRepository: UserRepository,
    private val storeRepository: StoreRepository,
) : ApplicationRunner {

    @Transactional
    override fun run(args: ApplicationArguments?) {
        // 1. 테스트용 호스트 유저 생성
        val hostUser = userRepository.save(User(
            id = UUID.randomUUID(),
            kakaoId = 12345678L,
            nickname = "한양대 학생회",
            role = UserRole.USER
        ))

        // 2. 테스트용 손님 유저 생성
        val guestUser = userRepository.save(User(
            id = UUID.randomUUID(),
            kakaoId = 87654321L,
            nickname = "배고픈손님",
            role = UserRole.USER
        ))

        // 3. 프론트 연결용 스토어 생성
        val now = LocalDateTime.now()
        val testStore = Store(
            id = UUID.fromString("550e8400-e29b-41d4-a716-446655440000"),
            name = "프론트연결 테스트용",
            description = "꺼져 시발",
            type = StoreType.FESTIVAL,
            host = hostUser,
            isActive = true,
        )

        testStore.timeSlots.add(
            StoreTimeSlot(
                store = testStore,
                startTime = now.minusHours(24),
                endTime = now.minusHours(16),
            )
        )

        testStore.timeSlots.add(
            StoreTimeSlot(
                store = testStore,
                startTime = now.plusHours(2),
                endTime = now.plusHours(10),
            )
        )

        val saved = storeRepository.save(testStore)


        println("--------------------------------------------------")
        println("✅ 테스트 데이터 초기화 완료")
        println("Host ID: ${hostUser.id}")
        println("Guest ID: ${guestUser.id}")
        println("Test Store ID: ${testStore.id}")
        println("--------------------------------------------------")
    }
}