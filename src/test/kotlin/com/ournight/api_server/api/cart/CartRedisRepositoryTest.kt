//package com.ournight.api_server.api.cart
//
//
//import org.assertj.core.api.Assertions.assertThat
//import org.assertj.core.api.Assertions.assertThatThrownBy
//import com.ournight.api_server.domain.order.model.CommitStartResult
//import com.ournight.api_server.domain.order.model.RateLimitExceededException
//import com.ournight.api_server.domain.order.repository.CartRedisRepository
//import org.junit.jupiter.api.BeforeEach
//import org.junit.jupiter.api.DisplayName
//import org.junit.jupiter.api.Test
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.boot.test.autoconfigure.data.redis.DataRedisTest
//import org.springframework.context.annotation.Import
//import org.springframework.data.redis.core.StringRedisTemplate
//import org.springframework.test.context.DynamicPropertyRegistry
//import org.springframework.test.context.DynamicPropertySource
//import org.testcontainers.containers.GenericContainer
//import org.testcontainers.junit.jupiter.Container
//import org.testcontainers.junit.jupiter.Testcontainers
//import org.testcontainers.utility.DockerImageName
//import java.util.UUID
//
//@DataRedisTest
//@Testcontainers
//@Import(CartRedisRepository::class)
//class CartRedisRepositoryTest @Autowired constructor(
//    private val repository: CartRedisRepository,
//    private val redisTemplate: StringRedisTemplate
//) {
//
//    // 1. Docker로 Redis 컨테이너 실행
//    companion object {
//        @Container
//        val redisContainer = GenericContainer(DockerImageName.parse("redis:7.0.15-alpine"))
//            .withExposedPorts(6379)
//
//        // 2. 컨테이너의 IP/Port를 스프링 설정에 덮어씌움
//        @JvmStatic
//        @DynamicPropertySource
//        fun redisProperties(registry: DynamicPropertyRegistry) {
//            registry.add("spring.data.redis.host", redisContainer::getHost)
//            registry.add("spring.data.redis.port") { redisContainer.getFirstMappedPort() }
//        }
//    }
//
//    // 테스트 데이터
//    private val tableId = UUID.randomUUID()
//    private val menuId1 = UUID.randomUUID()
//    private val menuId2 = UUID.randomUUID()
//    private val commitId = UUID.randomUUID()
//
//    @BeforeEach
//    fun setup() {
//        redisTemplate.connectionFactory?.connection?.flushAll()
//    }
//
//    @Test
//    @DisplayName("장바구니에 아이템을 담으면 버전(v)이 증가하고 메타정보가 반환된다")
//    fun addDeltaTest() {
//        // Given
//        val delta = 2
//
//        // When
//        val meta1 = repository.applyDeltaAtomic(tableId, menuId1, delta)
//        val meta2 = repository.applyDeltaAtomic(tableId, menuId2, 1)
//
//        // Then
//        assertThat(meta1.v).isEqualTo(1)
//        assertThat(meta1.locked).isFalse()
//
//        assertThat(meta2.v).isEqualTo(2) // 버전 증가 확인
//
//        // 실제 데이터 조회 확인
//        val snapshot = repository.getSnapshotAtomic(tableId)
//        assertThat(snapshot.items).hasSize(2)
//        assertThat(snapshot.items.find { it.menuId == menuId1 }?.qty).isEqualTo(2)
//    }
//
//    @Test
//    @DisplayName("Commit Start 성공 시: 락이 걸리고 스냅샷을 반환한다")
//    fun commitStartSuccessTest() {
//        // Given: 장바구니 세팅 (v=1)
//        repository.applyDeltaAtomic(tableId, menuId1, 2)
//        val currentMeta = repository.getMeta(tableId)
//        val seenVersion = currentMeta.v
//
//        // When
//        val result = repository.commitStart(tableId, commitId, seenVersion)
//
//        // Then
//        assertThat(result).isInstanceOf(CommitStartResult.Success::class.java)
//
//        val success = result as CommitStartResult.Success
//        assertThat(success.snapshot.items).hasSize(1)
//        assertThat(success.lockToken).isNotBlank()
//
//        // Verify Lock in Redis
//        val lockKey = "cart:commit_lock:$tableId"
//        assertThat(redisTemplate.hasKey(lockKey)).isTrue()
//    }
//
//    @Test
//    @DisplayName("Commit Start 실패 시: 버전이 다르면 Conflict 반환")
//    fun commitStartVersionMismatchTest() {
//        // Given
//        repository.applyDeltaAtomic(tableId, menuId1, 1)
//        val wrongVersion = 999
//
//        // When
//        val result = repository.commitStart(tableId, commitId, wrongVersion)
//
//        // Then
//        assertThat(result).isInstanceOf(CommitStartResult.VersionConflict::class.java)
//        val conflict = result as CommitStartResult.VersionConflict
//        assertThat(conflict.meta.v).isNotEqualTo(wrongVersion)
//    }
//
//    @Test
//    @DisplayName("Commit Start 실패 시: 이미 락이 걸려있으면 Locked 반환")
//    fun commitStartLockedTest() {
//        // Given
//        repository.applyDeltaAtomic(tableId, menuId1, 1)
//
//        // 강제로 락 설정 (다른 유저가 커밋 중인 상황 시뮬레이션)
//        redisTemplate.opsForValue().set("cart:commit_lock:$tableId", "some-other-token")
//
//        // When
//        val result = repository.commitStart(tableId, commitId, 1)
//
//        // Then
//        assertThat(result).isInstanceOf(CommitStartResult.Locked::class.java)
//    }
//
//    @Test
//    @DisplayName("Idempotency: 동일 commitId로 다시 요청하면 AlreadyCommitted 반환")
//    fun commitStartIdempotencyTest() {
//        // 1. 이미 성공적으로 끝난 커밋 상황 만들기
//        // (직접 Redis에 결과 키를 심어서 시뮬레이션)
//        val existingOrderId = UUID.randomUUID()
//        val resultKey = "cart:commit_result:$tableId:$commitId"
//        redisTemplate.opsForValue().set(resultKey, existingOrderId.toString())
//
//        // When
//        val result = repository.commitStart(tableId, commitId, 1)
//
//        // Then
//        assertThat(result).isInstanceOf(CommitStartResult.AlreadyCommitted::class.java)
//        assertThat((result as CommitStartResult.AlreadyCommitted).orderId).isEqualTo(existingOrderId)
//    }
//
//    @Test
//    @DisplayName("Commit Finalize: 데이터 정리 및 OrderPtr 생성")
//    fun commitFinalizeTest() {
//        // Given: 커밋 시작 -> 락 토큰 획득
//        repository.applyDeltaAtomic(tableId, menuId1, 1)
//        val startResult = repository.commitStart(tableId, commitId, 1) as CommitStartResult.Success
//
//        val orderId = UUID.randomUUID()
//
//        // When: Finalize 호출
//        repository.commitFinalize(
//            tableId,
//            commitId,
//            1,
//            orderId,
//            startResult.lockToken
//        )
//
//        // Then
//        // 1. 장바구니 데이터 삭제됨?
//        assertThat(redisTemplate.hasKey("cart:items:$tableId")).isFalse()
//        assertThat(redisTemplate.hasKey("cart:meta:$tableId")).isFalse()
//
//        // 2. 락 풀림?
//        assertThat(redisTemplate.hasKey("cart:commit_lock:$tableId")).isFalse()
//
//        // 3. OrderPtr 생성됨?
//        val orderPtrKey = "cart:order_ptr:$tableId"
//        assertThat(redisTemplate.opsForHash<String, String>().get(orderPtrKey, "orderId"))
//            .isEqualTo(orderId.toString())
//
//        // 4. Commit Result 저장됨? (60초 TTL)
//        val resultKey = "cart:commit_result:$tableId:$commitId"
//        assertThat(redisTemplate.opsForValue().get(resultKey)).isEqualTo(orderId.toString())
//    }
//
//    @Test
//    @DisplayName("Rate Limit: Delta(담기)는 1초에 10회까지 허용되고, 11회째는 차단된다")
//    fun rateLimitDeltaTest() {
//        // Given
//        val action = "delta" // Repository에 정의된 action 키
//
//        // When & Then
//        // 1. 10회까지는 성공해야 함 (Exception이 발생하면 안 됨)
//        repeat(10) {
//            repository.checkRateLimit(tableId, action)
//        }
//
//        // 2. 11회째는 RateLimitExceededException 발생해야 함
//        assertThatThrownBy {
//            repository.checkRateLimit(tableId, action)
//        }.isInstanceOf(RateLimitExceededException::class.java)
//            .hasFieldOrPropertyWithValue("retryAfterSeconds", 1L) // 최소 1초 대기
//    }
//
//    @Test
//    @DisplayName("Rate Limit: Commit(주문)은 5초에 1회만 허용된다")
//    fun rateLimitCommitTest() {
//        // Given
//        val action = "commit"
//
//        // When & Then
//        // 1. 첫 요청 성공
//        repository.checkRateLimit(tableId, action)
//
//        // 2. 즉시 재요청 시 실패 (Rate Limit)
//        assertThatThrownBy {
//            repository.checkRateLimit(tableId, action)
//        }.isInstanceOf(RateLimitExceededException::class.java)
//    }
//}