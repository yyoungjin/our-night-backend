package com.ournight.api_server.domain.order.service

import com.ournight.api_server.domain.order.model.CartItem
import com.ournight.api_server.domain.order.model.OutOfStockException
import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.model.SessionParticipant
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.StoreMenuStatus
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreMenuCategory
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreMenuCategoryRepository
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.user.repository.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest(
    properties = [
        "jwt.secret=test-secret-test-secret-test-secret-test-secret",
        "kakao.client-id=test",
        "kakao.client-secret=test",
        "app.dev.seed.enabled=false",
    ]
)
@Testcontainers(disabledWithoutDocker = true)
class MenuStatusConcurrencyIntegrationTest @Autowired constructor(
    private val cartService: CartServiceImpl,
    private val orderCreationService: OrderCreationService,
    private val transactionTemplate: TransactionTemplate,
    private val userRepository: UserRepository,
    private val storeRepository: StoreRepository,
    private val storeTimeSlotRepository: StoreTimeSlotRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeMenuCategoryRepository: StoreMenuCategoryRepository,
    private val storeMenuRepository: StoreMenuRepository,
    private val tableSessionRepository: TableSessionRepository,
    private val passRepository: PassRepository,
    private val sessionParticipantRepository: SessionParticipantRepository,
) {
    companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer<Nothing>("postgres:18").apply {
            withDatabaseName("ournight_test")
            withUsername("postgres")
            withPassword("postgres")
        }

        @Container
        @JvmStatic
        val redis = GenericContainer("redis:7").apply {
            withExposedPorts(6379)
        }

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { postgres.jdbcUrl }
            registry.add("spring.datasource.username") { postgres.username }
            registry.add("spring.datasource.password") { postgres.password }
            registry.add("spring.data.redis.host") { redis.host }
            registry.add("spring.data.redis.port") { redis.getMappedPort(6379) }
        }
    }

    private val executor = Executors.newFixedThreadPool(2)

    @AfterEach
    fun shutdownExecutor() {
        executor.shutdownNow()
    }

    @Test
    fun `cart add waits for menu status change and fails when menu becomes sold out`() {
        val fixture = createFixture()
        val lockAcquired = CountDownLatch(1)
        val releaseStatusChange = CountDownLatch(1)

        val statusChange = holdMenuLockAndMarkSoldOut(fixture, lockAcquired, releaseStatusChange)
        assertThat(lockAcquired.await(5, TimeUnit.SECONDS)).isTrue()

        val addToCart = executor.submit(Callable<Throwable?> {
            runCatching {
                cartService.addDelta(fixture.table.id!!, fixture.menu.id!!, 1)
            }.exceptionOrNull()
        })

        assertThat(addToCart.isDone).isFalse()
        releaseStatusChange.countDown()

        assertThat(addToCart.get(5, TimeUnit.SECONDS)).isInstanceOf(OutOfStockException::class.java)
        statusChange.get(5, TimeUnit.SECONDS)
    }

    @Test
    fun `order creation waits for menu status change and fails when menu becomes sold out`() {
        val fixture = createFixture()
        val lockAcquired = CountDownLatch(1)
        val releaseStatusChange = CountDownLatch(1)

        val statusChange = holdMenuLockAndMarkSoldOut(fixture, lockAcquired, releaseStatusChange)
        assertThat(lockAcquired.await(5, TimeUnit.SECONDS)).isTrue()

        val orderCreation = executor.submit(Callable<Throwable?> {
            runCatching {
                orderCreationService.createOrderFromCart(
                    tableId = fixture.table.id!!,
                    userId = fixture.user.id!!,
                    commitId = UUID.randomUUID(),
                    items = listOf(CartItem(menuId = fixture.menu.id!!, qty = 1)),
                    cartVersion = 1,
                )
            }.exceptionOrNull()
        })

        assertThat(orderCreation.isDone).isFalse()
        releaseStatusChange.countDown()

        assertThat(orderCreation.get(5, TimeUnit.SECONDS)).isInstanceOf(OutOfStockException::class.java)
        statusChange.get(5, TimeUnit.SECONDS)
    }

    private fun holdMenuLockAndMarkSoldOut(
        fixture: Fixture,
        lockAcquired: CountDownLatch,
        releaseStatusChange: CountDownLatch,
    ) = executor.submit {
        transactionTemplate.executeWithoutResult {
            val menu = storeMenuRepository.findByStoreIdAndIdForUpdate(fixture.store.id!!, fixture.menu.id!!)
                ?: error("menu not found")
            lockAcquired.countDown()
            assertThat(releaseStatusChange.await(5, TimeUnit.SECONDS)).isTrue()
            menu.status = StoreMenuStatus.NOT_AVAILABLE
        }
    }

    private fun createFixture(): Fixture {
        return transactionTemplate.execute {
            val now = LocalDateTime.now()
            val user = userRepository.save(
                User(
                    kakaoId = System.nanoTime(),
                    nickname = "test-user",
                )
            )
            val store = storeRepository.save(
                Store(
                    name = "test-store-${UUID.randomUUID()}",
                    type = StoreType.FESTIVAL,
                    host = user,
                    timeLimit = 120,
                )
            )
            val timeSlot = storeTimeSlotRepository.save(
                StoreTimeSlot(
                    store = store,
                    startTime = now.minusHours(1),
                    endTime = now.plusHours(1),
                )
            )
            val table = storeTableRepository.save(
                StoreTable(
                    store = store,
                    tableNumber = 1,
                    status = StoreTableStatus.OCCUPIED,
                )
            )
            val category = storeMenuCategoryRepository.save(
                StoreMenuCategory(
                    name = "food",
                    sequence = 1,
                    store = store,
                )
            )
            val menu = storeMenuRepository.save(
                StoreMenu(
                    category = category,
                    store = store,
                    name = "menu",
                    salePrice = BigDecimal("10000"),
                    status = StoreMenuStatus.ON_SALE,
                )
            )
            val session = tableSessionRepository.save(
                TableSession(
                    table = table,
                    timeSlot = timeSlot,
                    status = SessionStatus.ACTIVE,
                    startedAt = now.minusMinutes(10),
                    expiresAt = now.plusMinutes(100),
                )
            )
            val pass = passRepository.save(
                Pass(
                    user = user,
                    timeSlot = timeSlot,
                    status = PassStatus.ACTIVATED,
                    activatedAt = now.minusMinutes(10),
                    expiresAt = now.plusMinutes(100),
                )
            )
            sessionParticipantRepository.save(SessionParticipant(session = session, pass = pass))

            Fixture(
                user = user,
                store = store,
                table = table,
                menu = menu,
            )
        }!!
    }

    private data class Fixture(
        val user: User,
        val store: Store,
        val table: StoreTable,
        val menu: StoreMenu,
    )
}
