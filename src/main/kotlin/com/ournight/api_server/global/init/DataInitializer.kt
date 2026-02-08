package com.ournight.api_server.global.init

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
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

        println("--------------------------------------------------")
        println("✅ 테스트 데이터 초기화 완료")
        println("Host ID: ${hostUser.id}")
        println("Guest ID: ${guestUser.id}")
        println("--------------------------------------------------")
    }
}