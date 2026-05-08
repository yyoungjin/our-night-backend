package com.ournight.api_server.domain.session.service

import com.ournight.api_server.domain.notification.service.TableSummaryEventFactory
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

@Service
class SessionTimeOverService(
    private val tableSessionRepository: TableSessionRepository,
    private val tableSummaryEventFactory: TableSummaryEventFactory,
    private val eventPublisher: ApplicationEventPublisher,
    private val clock: Clock,
) {
    @Scheduled(fixedRate = 60_000)
    @Transactional
    fun markExpiredSessionsTimeOver() {
        val now = LocalDateTime.now(clock)
        val sessions = tableSessionRepository.findActiveSessionsPastTimeLimit(now)

        sessions.forEach { session ->
            session.markTimeOver()
            eventPublisher.publishEvent(tableSummaryEventFactory.create(session.table.id!!))
        }
    }
}
