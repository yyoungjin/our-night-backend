package com.ournight.api_server.api.client

import com.ournight.api_server.domain.order.repository.CartItemRepository
import com.ournight.api_server.domain.order.repository.CartRepository
import com.ournight.api_server.domain.order.service.CartService
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.GenericContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class CartResilienceTest {
    @Autowired private lateinit var cartService: CartService
    @Autowired private lateinit var cartRepository: CartRepository
    @Autowired private lateinit var cartItemRepository: CartItemRepository
    @Autowired private lateinit var storeMenuRepository: StoreMenuRepository
    @Autowired private lateinit var storeRepository: StoreRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var venueRepository: VenueRepository
    @Autowired private lateinit var redisTemplate: StringRedisTemplate

    companion object {
        @Container
        val redisContainer = GenericContainer<Nothing>("redis:alpine")
            .apply { withExposedPorts(6379) }

        @JvmStatic
        @DynamicPropertySource
        fun redisProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.data.redis.host") { redisContainer.host }
            registry.add("spring.data.redis.port") { redisContainer.getMappedPort(6379) }
        }
    }

    private var tableId: UUID = UUID.randomUUID()
    private lateinit var menuId: UUID
    private lateinit var userId: UUID

    @BeforeEach
    fun setup() {
        val venue = venueRepository.save(Venue(name = "페스티벌 현장", latitude = 0.0, longitude = 0.0, address = "서울", isPartner = true))
        val host = userRepository.save(User(kakaoId = 111, nickname = "host"))
        val customer = userRepository.save(User(kakaoId = 222, nickname = "festival_goer"))
        this.userId = customer.id!!

        val store = storeRepository.save(Store(
            name = "인기 푸드트럭", type = StoreType.FESTIVAL, host = host, venue = venue,
            bankName = "K", accountNumber = "123", isActive = true
        ))

        val menu = storeMenuRepository.save(StoreMenu(
            store = store, name = "생맥주", salePrice = BigDecimal(5000), status = MenuStatus.ON_SALE
        ))
        this.menuId = menu.id!!

        // Redis 초기화 (이전 테스트 데이터 간섭 방지)
        redisTemplate.connectionFactory?.connection?.serverCommands()?.flushAll()
    }

    @AfterEach
    fun tearDown() {
        cartItemRepository.deleteAll()
        cartRepository.deleteAll()
        storeMenuRepository.deleteAll()
        storeRepository.deleteAll()
        userRepository.deleteAll()
        venueRepository.deleteAll()
    }

    @Test
    @DisplayName("[네트워크 불안정 시뮬레이션] 한 유저가 버튼을 5번 연타(동일 RequestId) -> 1개만 담겨야 함")
    fun franticClickTest() {
        // Given
        val threadCount = 5
        val executorService = Executors.newFixedThreadPool(threadCount)
        val latch = CountDownLatch(threadCount)

        // ★ 핵심: 네트워크 재시도나 더블 클릭은 "동일한 Request ID"를 가짐
        val idempotencyKey = UUID.randomUUID().toString()

        val successCount = AtomicInteger(0)
        val rejectCount = AtomicInteger(0) // "처리 중입니다" 또는 이미 처리됨

        // When
        for (i in 0 until threadCount) {
            executorService.submit {
                try {
                    cartService.addItemToCart(tableId, menuId, 1, userId, idempotencyKey)
                    successCount.incrementAndGet()
                } catch (e: Exception) {
                    println("중복 요청 차단됨: ${e.message}")
                    rejectCount.incrementAndGet()
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await()

        // Then
        // 1. DB에는 정확히 1개만 저장되어야 함 (수량이 5가 되면 안 됨)
        val cart = cartRepository.findByTableId(tableId)
        val item = cart!!.items.find { it.menuId == menuId }!!

        assertEquals(1, item.quantity, "멱등성 키가 동일한 5번의 요청에 대해 수량이 1이어야 합니다.")

        println("성공 호출 수(최초): ${successCount.get()}")
    }

    @Test
    @DisplayName("[폭주 시뮬레이션] 100명의 유저가 각각 네트워크 지연으로 3번씩 중복 전송 -> 총 100개만 담겨야 함")
    fun crowdSurgeWithRetriesTest() {
        // Given
        val userCount = 100
        val retriesPerUser = 3 // 한 명당 3번씩 요청을 보냄 (총 300 요청)
        val totalRequestCount = userCount * retriesPerUser

        val executorService = Executors.newFixedThreadPool(32)
        val latch = CountDownLatch(totalRequestCount)

        // When
        for (i in 0 until userCount) {
            // 각 유저마다 고유한 Request ID 생성
            val uniqueRequestId = UUID.randomUUID().toString()

            // 유저 1명이 3번 따닥 누름
            for (j in 0 until retriesPerUser) {
                executorService.submit {
                    try {
                        cartService.addItemToCart(tableId, menuId, 1, userId, uniqueRequestId)
                    } catch (e: Exception) {
                        // "요청이 처리 중입니다" 등 무시
                    } finally {
                        latch.countDown()
                    }
                }
            }
        }

        latch.await()

        val cart = cartRepository.findByTableId(tableId)
        val item = cart!!.items.find { it.menuId == menuId }!!

        assertEquals(100, item.quantity, "중복 요청이 포함된 300회의 트래픽 중 유효 요청 100회만 반영되어야 합니다.")
    }
}