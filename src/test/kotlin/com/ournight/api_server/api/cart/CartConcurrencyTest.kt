//package com.ournight.api_server.api.cart
//
//import com.ournight.api_server.domain.order.model.CommitStartResult
//import com.ournight.api_server.domain.order.model.RateLimitExceededException
//import com.ournight.api_server.domain.order.repository.CartRedisRepository
//import org.assertj.core.api.Assertions.assertThat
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
//import java.util.concurrent.CountDownLatch
//import java.util.concurrent.Executors
//import java.util.concurrent.atomic.AtomicInteger
//
//@DataRedisTest
//@Testcontainers
//@Import(CartRedisRepository::class)
//class CartConcurrencyTest @Autowired constructor(
//    private val repository: CartRedisRepository,
//    private val redisTemplate: StringRedisTemplate
//) {
//
//    companion object {
//        @Container
//        val redisContainer = GenericContainer(DockerImageName.parse("redis:7.0.15-alpine"))
//            .withExposedPorts(6379)
//
//        @JvmStatic
//        @DynamicPropertySource
//        fun redisProperties(registry: DynamicPropertyRegistry) {
//            registry.add("spring.data.redis.host", redisContainer::getHost)
//            registry.add("spring.data.redis.port") { redisContainer.getFirstMappedPort() }
//        }
//    }
//
//    private val tableId = UUID.randomUUID()
//    private val menuId = UUID.randomUUID()
//
//    @Test
//    @DisplayName("🔥 동시성 테스트: 100명이 동시에 같은 메뉴를 1개씩 담으면 총 100개가 되어야 한다")
//    fun concurrentAddDeltaTest() {
//        // Given
//        val threadCount = 100
//        val executorService = Executors.newFixedThreadPool(32) // 스레드 풀
//        val latch = CountDownLatch(threadCount) // 출발 신호용
//
//        // When
//        for (i in 0 until threadCount) {
//            executorService.submit {
//                try {
//                    repository.applyDeltaAtomic(tableId, menuId, 1)
//                } finally {
//                    latch.countDown()
//                }
//            }
//        }
//
//        latch.await() // 모든 스레드가 끝날 때까지 대기
//
//        // Then
//        val snapshot = repository.getSnapshotAtomic(tableId)
//        val item = snapshot.items.find { it.menuId == menuId }
//
//        assertThat(item).isNotNull
//        assertThat(item!!.qty).isEqualTo(100)
//        assertThat(snapshot.meta.v).isEqualTo(100) // 버전도 정확히 100번 증가해야 함
//    }
//
//    @Test
//    @DisplayName("🔥 동시성 테스트: 같은 버전(v)을 보고 10명이 동시에 주문(Commit)하면 딱 1명만 성공해야 한다")
//    fun concurrentCommitTest() {
//        // Given: 장바구니에 아이템 1개 담기 (v=1 상태)
//        repository.applyDeltaAtomic(tableId, menuId, 1)
//        val seenVersion = 1
//
//        val threadCount = 10
//        val executorService = Executors.newFixedThreadPool(10)
//        val readyLatch = CountDownLatch(threadCount) // 준비 완료 신호
//        val startLatch = CountDownLatch(1)           // 땅! 출발 신호
//        val doneLatch = CountDownLatch(threadCount)  // 종료 확인 신호
//
//        val successCount = AtomicInteger(0)
//        val lockedCount = AtomicInteger(0)
//        val conflictCount = AtomicInteger(0)
//
//        // When
//        for (i in 0 until threadCount) {
//            executorService.submit {
//                readyLatch.countDown() // 나 준비됨
//                try {
//                    startLatch.await() // 시작 신호 대기 (동시 출발을 위해)
//
//                    // 각자 다른 commitId로 시도 (하지만 tableId, seenVersion은 같음)
//                    val result = repository.commitStart(tableId, UUID.randomUUID(), seenVersion)
//
//                    when (result) {
//                        is CommitStartResult.Success -> successCount.incrementAndGet()
//                        is CommitStartResult.Locked -> lockedCount.incrementAndGet()
//                        is CommitStartResult.VersionConflict -> conflictCount.incrementAndGet()
//                        is CommitStartResult.OrderConflict -> conflictCount.incrementAndGet()
//                        else -> {}
//                    }
//                } finally {
//                    doneLatch.countDown()
//                }
//            }
//        }
//
//        readyLatch.await() // 모든 스레드가 준비될 때까지 대기
//        startLatch.countDown() // 시작!
//        doneLatch.await() // 모든 작업 끝날 때까지 대기
//
//        // Then
//        // 1. 성공은 무조건 1명이어야 함
//        assertThat(successCount.get()).isEqualTo(1)
//
//        // 2. 나머지는 실패(Locked 혹은 Conflict)해야 함
//        // (Redis 처리가 워낙 빨라서 1명이 Lock 잡고 끝내버리면 뒤따라오는 애들은 VersionConflict가 날 수도 있고,
//        //  Lock 잡혀있는 도중에 들어오면 Locked가 날 수도 있음. 합쳐서 9건이면 됨)
//        assertThat(lockedCount.get() + conflictCount.get()).isEqualTo(threadCount - 1)
//
//        println("Success: ${successCount.get()}, Locked: ${lockedCount.get()}, Conflict: ${conflictCount.get()}")
//    }
//
//    @Test
//    @DisplayName("🔥 Rate Limit 동시성: 50명이 동시에 '담기'를 시도하면, 허용량(10명)만 성공하고 40명은 429 에러가 나야 한다")
//    fun concurrentRateLimitTest() {
//        // Given
//        val limitCount = 10 // 1초당 허용량
//        val threadCount = 50 // 시도하는 사람 수
//        val executorService = Executors.newFixedThreadPool(32)
//        val readyLatch = CountDownLatch(threadCount)
//        val startLatch = CountDownLatch(1)
//        val doneLatch = CountDownLatch(threadCount)
//
//        val successCount = AtomicInteger(0)
//        val blockedCount = AtomicInteger(0)
//
//        // When
//        for (i in 0 until threadCount) {
//            executorService.submit {
//                readyLatch.countDown()
//                try {
//                    startLatch.await() // 동시 출발
//
//                    // 1. Rate Limit 검사
//                    repository.checkRateLimit(tableId, "delta")
//
//                    // 2. 통과했으면 실제 로직 (여기선 카운트만 증가)
//                    successCount.incrementAndGet()
//
//                } catch (e: RateLimitExceededException) {
//                    blockedCount.incrementAndGet()
//                } catch (e: Exception) {
//                    e.printStackTrace()
//                } finally {
//                    doneLatch.countDown()
//                }
//            }
//        }
//
//        readyLatch.await()
//        startLatch.countDown() // GO!
//        doneLatch.await()
//
//        // Then
//        // Redis Lua Script의 원자성 덕분에 정확히 limitCount만큼만 성공해야 함
//        assertThat(successCount.get()).isEqualTo(limitCount)
//        assertThat(blockedCount.get()).isEqualTo(threadCount - limitCount)
//
//        println("Rate Limit Test -> Success: ${successCount.get()}, Blocked: ${blockedCount.get()}")
//    }
//}