package com.ournight.api_server.api.notification

import com.ournight.api_server.domain.notification.event.PaymentVerificationNeededEvent
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

class PosTransactionConsistencyTest : BaseIntegrationTest() {

    @Autowired lateinit var testService: TransactionalTestService
    @Autowired lateinit var redisTemplate: StringRedisTemplate

    @Test
    @DisplayName("[4.1 Consistency] 트랜잭션이 롤백되면 Redis 알림도 전송되지 않아야 한다")
    fun rollbackPreventsNotification() {
        val storeId = UUID.randomUUID()
        val streamKey = "notification:store:$storeId"

        // When: 트랜잭션 내에서 이벤트를 발행하지만, 예외가 발생하여 롤백됨
        try {
            testService.publishAndFail(storeId)
        } catch (e: RuntimeException) {
            // Expected
        }

        // Then: Redis Stream은 비어 있어야 함
        val size = redisTemplate.opsForStream<String, String>().size(streamKey)
        assertThat(size).isEqualTo(0L)
    }

    @Test
    @DisplayName("[4.1 Consistency] 트랜잭션이 커밋되면 Redis 알림이 전송된다")
    fun commitSendsNotification() {
        val storeId = UUID.randomUUID()
        val streamKey = "notification:store:$storeId"

        // When: 정상 커밋
        testService.publishAndCommit(storeId)

        // Then: 데이터 존재 확인
        val size = redisTemplate.opsForStream<String, String>().size(streamKey)
        assertThat(size).isGreaterThan(0L)
    }
}

/**
 * 트랜잭션 테스트를 돕기 위한 헬퍼 컴포넌트
 * 실제 서비스(OrderCommandService)는 의존성이 많으므로 동작 방식이 동일한 축소판을 사용
 */
@Component
class TransactionalTestService(
    private val eventPublisher: ApplicationEventPublisher
) {
    @Transactional
    fun publishAndFail(storeId: UUID) {
        // 이벤트 발행 (TransactionPhase.AFTER_COMMIT 리스너가 대기 중)
        eventPublisher.publishEvent(
            PaymentVerificationNeededEvent(storeId, UUID.randomUUID(), "1", BigDecimal.TEN)
        )
        // 강제 예외 -> 롤백 발생
        throw RuntimeException("Rollback Trigger")
    }

    @Transactional
    fun publishAndCommit(storeId: UUID) {
        eventPublisher.publishEvent(
            PaymentVerificationNeededEvent(storeId, UUID.randomUUID(), "1", BigDecimal.TEN)
        )
        // 정상 종료 -> 커밋 -> AFTER_COMMIT 리스너 실행
    }
}