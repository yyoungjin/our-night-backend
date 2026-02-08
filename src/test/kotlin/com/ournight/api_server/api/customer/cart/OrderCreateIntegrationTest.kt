//package com.ournight.api_server.api.customer.cart
//
//import com.ournight.api_server.domain.order.repository.OrderItemRepository
//import com.ournight.api_server.domain.order.repository.OrderRepository
//import com.ournight.api_server.domain.order.service.CartService
//import com.ournight.api_server.domain.order.service.OrderCommandService
//import com.ournight.api_server.domain.store.application.StoreTableService
//import com.ournight.api_server.domain.store.dao.StoreMenuRepository
//import com.ournight.api_server.domain.store.dao.StoreRepository
//import com.ournight.api_server.domain.store.dao.StoreTableRepository
//import com.ournight.api_server.domain.store.domain.*
//import com.ournight.api_server.domain.store.service.StoreTableStatus
//import com.ournight.api_server.domain.user.model.User
//import com.ournight.api_server.domain.user.model.UserRole
//import com.ournight.api_server.domain.user.repository.UserRepository
//import com.ournight.api_server.domain.venue.model.Venue
//import com.ournight.api_server.domain.venue.repository.VenueRepository
//import jakarta.persistence.EntityManager
//import org.assertj.core.api.Assertions.assertThat
//import org.assertj.core.api.Assertions.assertThatThrownBy
//import org.junit.jupiter.api.BeforeEach
//import org.junit.jupiter.api.DisplayName
//import org.junit.jupiter.api.Test
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.data.redis.core.StringRedisTemplate
//import org.springframework.test.context.DynamicPropertyRegistry
//import org.springframework.test.context.DynamicPropertySource
//import org.springframework.transaction.annotation.Propagation
//import org.springframework.transaction.annotation.Transactional
//import org.springframework.transaction.support.TransactionTemplate
//import org.testcontainers.containers.GenericContainer
//import org.testcontainers.containers.PostgreSQLContainer
//import org.testcontainers.junit.jupiter.Container
//import org.testcontainers.junit.jupiter.Testcontainers
//import org.testcontainers.utility.DockerImageName
//import java.math.BigDecimal
//import java.time.LocalDateTime
//import java.util.*
//import java.util.concurrent.CountDownLatch
//import java.util.concurrent.Executors
//import java.util.concurrent.atomic.AtomicInteger
//
//@SpringBootTest
//@Testcontainers
//class OrderCreateIntegrationTest @Autowired constructor(
//    private val orderCommandService: OrderCommandService,
//    private val cartService: CartService,
//    private val storeTableService: StoreTableService, // 추가된 서비스
//    private val orderRepository: OrderRepository,
//    private val storeRepository: StoreRepository,
//    private val storeTableRepository: StoreTableRepository,
//    private val storeMenuRepository: StoreMenuRepository,
//    private val userRepository: UserRepository,
//    private val venueRepository: VenueRepository,
//    private val entityManager: EntityManager,
//    private val orderItemRepository: OrderItemRepository,
//) {
//    companion object {
//        @Container
//        val redisContainer = GenericContainer(DockerImageName.parse("redis:alpine")).withExposedPorts(6379)
//
//        @Container
//        val postgresContainer = PostgreSQLContainer(DockerImageName.parse("postgres:latest"))
//            .withDatabaseName("postgres")
//            .withUsername("postgres")
//            .withPassword("postgres")
//
//        @DynamicPropertySource
//        @JvmStatic
//        fun properties(registry: DynamicPropertyRegistry) {
//            registry.add("spring.data.redis.host") { redisContainer.host }
//            registry.add("spring.data.redis.port") { redisContainer.getMappedPort(6379) }
//            registry.add("spring.datasource.url") { postgresContainer.jdbcUrl }
//            registry.add("spring.datasource.username") { postgresContainer.username }
//            registry.add("spring.datasource.password") { postgresContainer.password }
//            registry.add("spring.jpa.hibernate.ddl-auto") { "create-drop" }
//        }
//    }
//
//    lateinit var store: Store
//    lateinit var table: StoreTable
//    lateinit var menu1: StoreMenu
//    lateinit var menu2: StoreMenu
//    val userId = UUID.randomUUID()
//    @Autowired lateinit var redisTemplate: StringRedisTemplate
//
//    lateinit var host: User // setup에서 만든 유저 저장용
//
//    @BeforeEach
//    fun setup() {
//        transactionTemplate.execute {
//            redisTemplate.connectionFactory?.connection?.serverCommands()?.flushAll()
//
//            orderItemRepository.deleteAllInBatch() // 1. 자식(주문 항목) 먼저 삭제
//            orderRepository.deleteAllInBatch()     // 2. 부모(주문) 삭제
//
//            storeMenuRepository.deleteAllInBatch()
//            storeTableRepository.deleteAllInBatch()
//            storeRepository.deleteAllInBatch()
//            venueRepository.deleteAllInBatch()
//            userRepository.deleteAllInBatch()
//
//            val randomSuffix = UUID.randomUUID().toString().substring(0, 8)
//
//            host = userRepository.save(User(kakaoId = System.currentTimeMillis(), nickname = "사장님", role = UserRole.ADMIN))
//            val venue = venueRepository.save(Venue(name = "축제장", detailLocation = "운동장"))
//
//            store = storeRepository.save(Store(
//                name = "테스트 주점_$randomSuffix",
//                type = StoreType.FESTIVAL,
//                host = host,
//                venue = venue,
//                bankName = "카뱅",
//                accountNumber = "ACC_$randomSuffix",
//                timeLimit = 180
//            ))
//
//            table = storeTableRepository.save(StoreTable(store = store, tableNumber = 1, status = StoreTableStatus.VACANT))
//
//            menu1 = storeMenuRepository.save(StoreMenu(store = store, name = "파전", salePrice = BigDecimal(15000), status = MenuStatus.ON_SALE))
//
//            cartService.clearCartSession(table.id!!)
//            entityManager.flush()
//            entityManager.clear()
//        }
//    }
//
//    // --- 헬퍼 메서드: 테이블 강제 점유 ---
//    private fun makeTableOccupiedManual(tableId: UUID) {
//        val t = storeTableRepository.findById(tableId).get()
//        t.status = StoreTableStatus.OCCUPIED
//        t.occupiedAt = LocalDateTime.now()
//        storeTableRepository.saveAndFlush(t)
//        entityManager.clear()
//    }
//
//
//    @Test
//    @Transactional
//    @DisplayName("성공: 손님이 QR 스캔 시 자동으로 테이블이 점유되고 세션이 시작된다")
//    fun `customer qr scan auto session start test`() {
//        // [When] 1. QR 스캔 실행 (DB 커밋)
//        transactionTemplate.execute {
//            storeTableService.getStoreTableDetail(table.id!!)
//        }
//
//        // [Then] 2. 상태 확인
//        transactionTemplate.execute {
//            val occupiedTable = storeTableRepository.findById(table.id!!).get()
//            assertThat(occupiedTable.status).isEqualTo(StoreTableStatus.OCCUPIED)
//        }
//
//        // [Then] 3. 세션이 열린 상태이므로 담기가 성공해야 함
//        cartService.addItemToCart(table.id!!, store.id!!, menu1.id!!, 1, "req-1", System.currentTimeMillis())
//        val cart = cartService.getCart(table.id!!)
//        assertThat(cart.items).isNotEmpty()
//    }
//
//
//    @Test
//    @Transactional
//    @DisplayName("성공: 만료된 테이블을 스탭이 정리(Clear)한 후에야 새로운 손님이 QR 스캔을 할 수 있다")
//    fun `must clear expired table before next customer can scan`() {
//        // 1. [Given] 만료된 테이블 상태
//        val t = storeTableRepository.findById(table.id!!).get()
//        t.status = StoreTableStatus.OCCUPIED
//        t.occupiedAt = LocalDateTime.now().minusHours(4)
//        storeTableRepository.saveAndFlush(t)
//        entityManager.clear()
//
//        // 2. [Staff] 스탭이 와서 "정리 완료" 버튼 클릭
//        storeTableService.clearTable(table.id!!)
//        entityManager.flush()
//        entityManager.clear()
//
//        // 3. [Next Customer] 이제야 다음 손님이 QR을 찍었을 때 성공함
//        val response = storeTableService.getStoreTableDetail(table.id!!)
//
//        assertThat(response.tableNumber).isEqualTo(table.tableNumber)
//
//        val newTable = storeTableRepository.findById(table.id!!).get()
//        assertThat(newTable.status).isEqualTo(StoreTableStatus.OCCUPIED)
//        assertThat(newTable.occupiedAt).isAfter(LocalDateTime.now().minusMinutes(1))
//    }
//
//    @Test
//    @Transactional
//    @DisplayName("실패: 이용 시간이 만료된 후 손님이 다시 QR을 찍으면 접근이 차단되어야 한다")
//    fun `access denied when expired customer scans again`() {
//        // 1. [Given] 기존 손님 점유 및 이용 (시간 만료 시뮬레이션)
//        val t = storeTableRepository.findById(table.id!!).get()
//        t.status = StoreTableStatus.OCCUPIED
//        t.occupiedAt = LocalDateTime.now().minusHours(4) // 3시간 제한 만료됨
//        storeTableRepository.saveAndFlush(t)
//
//        // 장바구니에 데이터가 있는 상태 유지
//        cartService.addItemToCart(table.id!!, store.id!!, menu1.id!!, 1, "req-old", System.currentTimeMillis())
//        entityManager.clear()
//
//        // 2. [When & Then] 만료된 상태에서 QR 스캔 시 예외 발생 (옵션 A 로직 검증)
//        assertThatThrownBy {
//            storeTableService.getStoreTableDetail(table.id!!)
//        }.isInstanceOf(IllegalStateException::class.java)
//            .hasMessageContaining("이용 시간이 만료된 테이블")
//
//        // 3. [Then] 장바구니 데이터는 여전히 살아있어야 함 (자동 리셋되지 않음)
//        val cart = cartService.getCart(table.id!!)
//        assertThat(cart.items).isNotEmpty()
//        assertThat(cart.items[0].menuName).isEqualTo("파전")
//    }
//
//    @Test
//    @Transactional
//    @DisplayName("성공: 스탭이 만료된 테이블을 Clear한 후에야 새 손님이 QR 스캔 시 정상 진입된다")
//    fun `success scan after staff clear expired table`() {
//        // 1. [Given] 만료된 테이블 상태
//        val t = storeTableRepository.findById(table.id!!).get()
//        t.status = StoreTableStatus.OCCUPIED
//        t.occupiedAt = LocalDateTime.now().minusHours(4)
//        storeTableRepository.saveAndFlush(t)
//
//        // 2. [When] 스탭이 테이블 정리 실행
//        storeTableService.clearTable(table.id!!)
//        entityManager.flush()
//        entityManager.clear()
//
//        // 3. [Then] 이제 QR 스캔 시 새로운 세션으로 진입 성공
//        val response = storeTableService.getStoreTableDetail(table.id!!)
//        assertThat(response.tableNumber).isEqualTo(1)
//
//        val updatedTable = storeTableRepository.findById(table.id!!).get()
//        assertThat(updatedTable.status).isEqualTo(StoreTableStatus.OCCUPIED)
//        assertThat(updatedTable.occupiedAt).isAfter(LocalDateTime.now().minusSeconds(5))
//    }
//
//    // --- 0x20. 주문 로직 검증 ---
//
//    @Test
//    @Transactional // 일반 테스트는 롤백되도록 설정
//    @DisplayName("성공: 장바구니 주문 시 DB 저장 및 Redis 비우기 확인")
//    fun `order success flow`() {
//        // [Given] 반드시 QR 스캔을 통해 세션을 먼저 활성화해야 함
//        storeTableService.getStoreTableDetail(table.id!!)
//
//        cartService.addItemToCart(table.id!!, store.id!!, menu1.id!!, 2, "req-1", System.currentTimeMillis())
//        entityManager.flush()
//        entityManager.clear()
//
//        // [When]
//        // setup에서 만든 host.id를 사용하여 유효한 유저로 주문
//        val orderId = orderCommandService.createOrderFromCart(host.id!!, table.id!!, store.id!!)
//
//        // [Then]
//        val savedOrder = orderRepository.findById(orderId).get()
//        assertThat(savedOrder.totalAmount).isEqualByComparingTo(BigDecimal(30000))
//        assertThat(cartService.getCart(table.id!!).items).isEmpty()
//    }
//
//    @Test
//    @DisplayName("실패: 주문 전 가격이 변동되면 튕겨내야 한다")
//    fun `order failure when price changed`() {
//        // [Given] 1. 세션 열기
//        transactionTemplate.execute {
//            storeTableService.getStoreTableDetail(table.id!!)
//        }
//
//        // [Given] 2. 아이템 담기
//        cartService.addItemToCart(table.id!!, store.id!!, menu1.id!!, 1, "req-price", System.currentTimeMillis())
//
//        // [Given] 3. 가격 수정 (DB 커밋)
//        transactionTemplate.execute {
//            val m = storeMenuRepository.findById(menu1.id!!).get()
//            m.salePrice = BigDecimal(99999)
//            storeMenuRepository.saveAndFlush(m)
//        }
//
//        // [When & Then]
//        assertThatThrownBy {
//            // 별도 트랜잭션 없이 호출 (서비스 자체에 @Transactional 있음)
//            orderCommandService.createOrderFromCart(host.id!!, table.id!!, store.id!!)
//        }.isInstanceOf(IllegalStateException::class.java)
//            .hasMessageContaining("가격이 변경")
//    }
//
//    @Autowired
//    lateinit var transactionTemplate: TransactionTemplate
//
//    data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
//
//    @Test
//    @Transactional(propagation = Propagation.NOT_SUPPORTED)
//    @DisplayName("동시성: 한 테이블에서 동시에 두 명 이상이 주문 버튼 연타 시 1개만 성공")
//    fun `order concurrency test`() {
//        // [Given] 데이터 준비는 '새로운 트랜잭션'에서 확실히 커밋
//        val (testUserId, storeId, tableId) = transactionTemplate.execute {
//            val user = userRepository.save(User(kakaoId = 12345L, nickname = "손님", role = UserRole.USER))
//            storeTableService.getStoreTableDetail(table.id!!)
//            cartService.addItemToCart(table.id!!, store.id!!, menu1.id!!, 1, "req", System.currentTimeMillis())
//
//            // 여기서 flush()를 호출하면 transactionTemplate 안이라서 안전함
//            entityManager.flush()
//            Triple(user.id!!, store.id!!, table.id!!)
//        }!!
//
//        val threadCount = 3
//        val executor = Executors.newFixedThreadPool(threadCount)
//        val latch = CountDownLatch(threadCount)
//        val successCount = AtomicInteger(0)
//
//        // [When] 실제 멀티스레드 호출
//        repeat(threadCount) {
//            executor.submit {
//                try {
//                    orderCommandService.createOrderFromCart(testUserId, tableId, storeId)
//                    successCount.incrementAndGet()
//                } catch (e: Exception) {
//                    println("실패 사유: ${e.message}")
//                } finally {
//                    latch.countDown()
//                }
//            }
//        }
//        latch.await()
//
//        // [Then] 결과 검증도 트랜잭션 안에서 수행 (안전하게 조회하기 위해)
//        transactionTemplate.execute {
//            assertThat(successCount.get()).isEqualTo(1)
//            val orders = orderRepository.findAll().filter { it.storeTable.id == tableId }
//            assertThat(orders).hasSize(1)
//        }
//    }
//
//}