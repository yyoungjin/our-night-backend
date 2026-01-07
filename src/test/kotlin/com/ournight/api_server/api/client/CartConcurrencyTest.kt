package com.ournight.api_server.api.client

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.ournight.api_server.domain.order.repository.CartItemRepository
import com.ournight.api_server.domain.order.repository.CartRepository
import com.ournight.api_server.domain.order.service.CartService
import com.ournight.api_server.domain.store.domain.MenuStatus
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.repository.VenueRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.redis.connection.MessageListener
import org.springframework.data.redis.listener.ChannelTopic
import org.springframework.data.redis.listener.RedisMessageListenerContainer
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.GenericContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class CartConcurrencyTest {

    @Autowired private lateinit var cartService: CartService
    @Autowired private lateinit var cartRepository: CartRepository
    @Autowired private lateinit var cartItemRepository: CartItemRepository
    @Autowired private lateinit var storeMenuRepository: StoreMenuRepository
    @Autowired private lateinit var storeRepository: StoreRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var venueRepository: VenueRepository

    @Autowired private lateinit var redisContainer: RedisMessageListenerContainer
    @Autowired private lateinit var topic: ChannelTopic
    @Autowired private lateinit var objectMapper: ObjectMapper

    companion object {
        // Redis 컨테이너 정의 (테스트 시작 시 Docker로 Redis 실행)
        @Container
        val redisContainer = GenericContainer<Nothing>("redis:alpine")
            .apply { withExposedPorts(6379) }

        // 실행된 Redis의 Host/Port 정보를 Spring 설정에 주입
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
    private lateinit var storeId: UUID

    @BeforeEach
    fun setup() {
        val venue = venueRepository.save(Venue(name = "테스트 베뉴", latitude = 0.0, longitude = 0.0, address = "주소", isPartner = false))
        val host = userRepository.save(User(kakaoId = 123, nickname = "host"))
        val customer = userRepository.save(User(kakaoId = 456, nickname = "customer"))
        this.userId = customer.id!!

        val store = storeRepository.save(Store(
            name = "테스트 가게", type = StoreType.FESTIVAL, host = host, venue = venue,
            bankName = "B", accountNumber = "1", isActive = true
        ))
        this.storeId = store.id!!

        val menu = storeMenuRepository.save(StoreMenu(
            store = store, name = "테스트 메뉴", salePrice = BigDecimal(1000), status = MenuStatus.ON_SALE
        ))
        this.menuId = menu.id!!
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
    fun `동시성_100명_요청_시_데드락_재시도_및_정합성_검증`() {
        // Given
        val threadCount = 100
        val executorService = Executors.newFixedThreadPool(32)
        val dbLatch = CountDownLatch(threadCount)

        // 성공 및 실패 횟수 추적 (AtomicInteger 사용)
        val successCount = AtomicInteger(0)
        val failCount = AtomicInteger(0)

        val receivedMessages = CopyOnWriteArrayList<String>()
        val testListener = MessageListener { message, _ ->
            receivedMessages.add(String(message.body))
        }
        redisContainer.addMessageListener(testListener, topic)

        // When
        for (i in 0 until threadCount) {
            executorService.submit {
                var attempt = 0
                var done = false

                // [테스트 레벨 재시도 로직] -> 데드락 발생 시 최대 3번까지 재시도하여 성공시키려는 노력
                while (!done && attempt < 3) {
                    try {
                        attempt++
                        cartService.addItemToCart(tableId, menuId, 1, userId)

                        // 예외가 안 나면 성공
                        successCount.incrementAndGet()
                        done = true

                    } catch (e: Exception) {
                        // 데드락 등의 에러 발생 시 잠시 대기 후 재시도
                        if (attempt == 3) {
                            failCount.incrementAndGet()
                            println("최종 실패 ($i): ${e.message}")
                        } else {
                            Thread.sleep(100) // 0.1초 대기 후 재시도
                        }
                    }
                }
                dbLatch.countDown()
            }
        }

        dbLatch.await()
        Thread.sleep(1000) // Redis 메시지 수신 대기

        // Then 1: 결과 리포트 출력
        val finalSuccess = successCount.get()
        val finalFail = failCount.get()
        println("=== 테스트 결과: 성공 $finalSuccess / 실패 $finalFail ===")

        // Then 2: DB 데이터 정합성 검증
        // 100개가 다 성공하지 못했더라도, '성공한 횟수'만큼은 DB에 정확히 반영되어야 함
        val cart = cartRepository.findByTableId(tableId)

        if (finalSuccess > 0) {
            // 성공한 건이 하나라도 있다면 장바구니가 있어야 함
            assertTrue(cart != null, "성공한 요청이 있는데 장바구니가 없습니다.")

            val cartItem = cart!!.items.find { it.menuId == menuId }
            assertEquals(finalSuccess, cartItem?.quantity ?: 0, "DB 수량이 성공 횟수와 일치하지 않습니다.")
        } else {
            // 전부 실패했다면 장바구니가 없거나 아이템이 없어야 함
            if (cart != null && cart.items.isNotEmpty()) {
                assertEquals(0, cart.items.first().quantity)
            }
        }

        // Then 3: Redis Pub/Sub 메시지 검증
        // 최종적으로 성공한 수량(예: 100 or 99)에 해당하는 메시지가 왔는지 확인
        if (finalSuccess > 0) {
            val hasFinalUpdate = receivedMessages.any { jsonStr ->
                try {
                    val payload = objectMapper.readValue<Map<String, Any>>(jsonStr)
                    val items = payload["items"] as? List<Map<String, Any>>
                    items?.any { item ->
                        val q = item["quantity"].toString().toInt()
                        val mId = item["menuId"].toString()
                        mId == menuId.toString() && q == finalSuccess
                    } ?: false
                } catch (e: Exception) {
                    false
                }
            }
            assertTrue(hasFinalUpdate, "성공한 최종 수량($finalSuccess)에 대한 Redis 알림이 오지 않았습니다.")
        }

        redisContainer.removeMessageListener(testListener)
    }

    @Test
    @DisplayName("100명이 동시에 추가해도 데드락 없이 정확히 100개가 담겨야 한다 (Native Upsert 검증)")
    fun concurrentAddItemTest() {
        // Given
        val threadCount = 100
        val executorService = Executors.newFixedThreadPool(32)
        val latch = CountDownLatch(threadCount)

        // 에러 발생 확인용
        val errorCount = AtomicInteger(0)

        // Redis 메시지 수집
        val receivedMessages = CopyOnWriteArrayList<String>()
        val testListener = MessageListener { message, _ ->
            receivedMessages.add(String(message.body))
        }
        redisContainer.addMessageListener(testListener, topic)

        // When
        for (i in 0 until threadCount) {
            executorService.submit {
                try {
                    // 더 이상 Retry 로직이 필요 없음! 그냥 호출하면 됨.
                    cartService.addItemToCart(tableId, menuId, 1, userId)
                } catch (e: Exception) {
                    println("에러 발생: ${e.message}")
                    errorCount.incrementAndGet()
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await()
        Thread.sleep(1000) // Redis 수신 대기

        // Then 1: 에러가 0건이어야 함 (데드락 40P01 발생 시 실패)
        assertEquals(0, errorCount.get(), "동시성 테스트 중 에러가 발생했습니다.")

        // Then 2: DB 데이터 검증
        // JPA 캐시 무시하고 DB에서 직접 확인하기 위해 repo 다시 조회
        val cart = cartRepository.findByTableId(tableId)!!
        val cartItem = cart.items.find { it.menuId == menuId }!!

        assertEquals(100, cartItem.quantity, "최종 수량이 100개가 아닙니다.")

        // Then 3: Redis 알림 검증
        // 100개가 되었다는 메시지가 마지막 즈음에 왔는지 확인
        val hasFinalCount = receivedMessages.any { json ->
            // JSON 파싱 로직 (간소화)
            json.contains("\"quantity\":100") || json.contains("100")
        }
        assertTrue(hasFinalCount, "최종 수량 100에 대한 알림이 오지 않았습니다.")

        redisContainer.removeMessageListener(testListener)
    }

    @Test
    @DisplayName("장바구니 수정, 삭제, 비우기 기능 통합 테스트")
    fun cartLifecycleTest() {
        // 1. 아이템 추가 (5개)
        cartService.addItemToCart(tableId, menuId, 5, userId)

        var cart = cartService.getCart(tableId)
        assertEquals(1, cart.items.size)
        assertEquals(5, cart.items[0].quantity)

        // 2. 수량 변경 (5 -> 10)
        cartService.updateItemQuantity(tableId, menuId, 10)

        cart = cartService.getCart(tableId)
        assertEquals(10, cart.items[0].quantity)

        // 3. 수량을 0으로 변경 시 삭제되어야 함
        cartService.updateItemQuantity(tableId, menuId, 0)

        cart = cartService.getCart(tableId)
        assertTrue(cart.items.isEmpty(), "수량이 0이 되면 삭제되어야 합니다.")

        // 4. 다시 추가 후 전체 비우기
        cartService.addItemToCart(tableId, menuId, 3, userId)
        cartService.clearCart(tableId)

        cart = cartService.getCart(tableId)
        assertTrue(cart.items.isEmpty(), "장바구니 비우기 후에는 아이템이 없어야 합니다.")
    }

    @Test
    @DisplayName("품절된 메뉴는 담을 수 없다")
    fun soldOutMenuTest() {
        // Given: 메뉴 상태를 SOLD_OUT으로 변경
        val menu = storeMenuRepository.findById(menuId).get()
        menu.status = MenuStatus.SOLD_OUT
        storeMenuRepository.save(menu)

        // When & Then
        val exception = assertThrows(IllegalStateException::class.java) {
            cartService.addItemToCart(tableId, menuId, 1, userId)
        }
        assertEquals("품절된 메뉴입니다.", exception.message)
    }
}