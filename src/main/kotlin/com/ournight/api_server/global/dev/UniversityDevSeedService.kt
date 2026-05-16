package com.ournight.api_server.global.dev

import com.ournight.api_server.domain.university.model.University
import com.ournight.api_server.domain.university.repository.UniversityRepository
import jakarta.transaction.Transactional
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class UniversityDevSeedService(
    private val universityRepository: UniversityRepository
) {
    private val log = LoggerFactory.getLogger(UniversityDevSeedService::class.java)

    @Transactional
    fun seed() {
        if (universityRepository.count() > 0L) {
            log.info("[UniversityDevSeedService] universities already exist. skip seed.")
            return
        }

        val universities = listOf(
            University(name = "한양대학교", latitude = 37.55383, longitude = 127.04000),
            University(name = "이화여자대학교", latitude = 37.55712, longitude = 126.94143),
            University(name = "세종대학교", latitude = 37.55080, longitude = 127.07423),
            University(name = "홍익대학교", latitude = 37.55038, longitude = 126.92577),
        )

        universityRepository.saveAll(universities)
        log.info("[UniversityDevSeedService] seed completed. count={}", universities.size)
    }
}
