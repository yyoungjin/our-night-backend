package com.ournight.api_server.domain.order.service

import com.ournight.api_server.domain.notification.service.TableSummaryEventFactory
import com.ournight.api_server.domain.order.domain.Order
import com.ournight.api_server.domain.order.domain.OrderItem
import com.ournight.api_server.domain.order.model.CartItem
import com.ournight.api_server.domain.order.model.IssueStatus
import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.order.repository.IssueRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.pass.repository.PassRepository
import com.ournight.api_server.domain.session.model.SessionStatus
import com.ournight.api_server.domain.session.model.TableSession
import com.ournight.api_server.domain.session.repository.SessionParticipantRepository
import com.ournight.api_server.domain.session.repository.TableSessionRepository
import com.ournight.api_server.domain.session.service.SessionService
import com.ournight.api_server.domain.session.service.SessionTimeResolver
import com.ournight.api_server.domain.store.dao.StoreMenuRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.domain.store.domain.StoreType
import com.ournight.api_server.domain.store.model.StoreMenuCategory
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional
import java.util.UUID
import kotlin.test.assertFailsWith

class OrderBusinessRequirementsTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 5, 12, 11, 0)
    private val clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    private val sessionTimeResolver = SessionTimeResolver(clock)

    @Test
    fun `cart order creation is blocked when the active session is time over`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(fixture.expiredCurrentSession)

        val orderCreationService = orderCreationService(
            tableSessionRepository = tableSessionRepository,
            storeTimeSlotService = storeTimeSlotServiceReturning(fixture.currentSlot),
        )

        val exception = assertFailsWith<BusinessException> {
            orderCreationService.createOrderFromCart(
                tableId = fixture.currentTable.id!!,
                userId = UUID.randomUUID(),
                commitId = UUID.randomUUID(),
                items = listOf(CartItem(menuId = UUID.randomUUID(), qty = 1)),
                cartVersion = 1,
            )
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.TIMESLOT_EXPIRED)
    }

    @Test
    fun `active POS order summary only counts orders in the current active time slot`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val issueRepository = mock(IssueRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.currentSession, fixture.oldSession))
        `when`(orderRepository.findBySessionIds(listOf(fixture.currentSession.id!!, fixture.oldSession.id!!)))
            .thenReturn(listOf(fixture.currentOrder, fixture.oldOrder))
        `when`(issueRepository.findAllByStatusAndOrderIds(IssueStatus.EXECUTED, listOf(fixture.currentOrder.id!!)))
            .thenReturn(emptyList())
        `when`(
            issueRepository.findAllByStatusAndOrderIds(
                IssueStatus.EXECUTED,
                listOf(fixture.currentOrder.id!!, fixture.oldOrder.id!!),
            )
        )
            .thenReturn(emptyList())

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = mock(OrderItemRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = issueRepository,
            storeTimeSlotService = storeTimeSlotServiceReturning(fixture.currentSlot),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val response = service.listActiveTables(fixture.store.id!!)

        val currentTable = response.tables.single { it.tableId == fixture.currentTable.id }
        val oldTable = response.tables.single { it.tableId == fixture.oldTable.id }

        assertThat(response.timeSlotId).isEqualTo(fixture.currentSlot.id)
        assertThat(currentTable.itemCount).isEqualTo(1)
        assertThat(oldTable.itemCount).isZero()
    }

    private fun orderCreationService(
        tableSessionRepository: TableSessionRepository,
        storeTimeSlotService: StoreTimeSlotService,
    ): OrderCreationService {
        val storeTableRepository = mock(StoreTableRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val sessionService = mock(SessionService::class.java)
        val eventPublisher = mock(ApplicationEventPublisher::class.java)
        val tableSummaryEventFactory = TableSummaryEventFactory(
            storeTableRepository = storeTableRepository,
            tableSessionRepository = tableSessionRepository,
            orderRepository = orderRepository,
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        return OrderCreationService(
            orderRepository = orderRepository,
            sessionService = sessionService,
            storeMenuRepository = mock(StoreMenuRepository::class.java),
            storeTimeSlotService = storeTimeSlotService,
            tableSessionRepository = tableSessionRepository,
            passRepository = mock(PassRepository::class.java),
            sessionParticipantRepository = mock(SessionParticipantRepository::class.java),
            eventPublisher = eventPublisher,
            tableSummaryEventFactory = tableSummaryEventFactory,
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )
    }

    private fun storeTimeSlotServiceReturning(slot: StoreTimeSlot): StoreTimeSlotService {
        val storeTimeSlotRepository = mock(StoreTimeSlotRepository::class.java)
        `when`(
            storeTimeSlotRepository.findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                slot.store.id!!,
                now,
                now,
            )
        ).thenReturn(listOf(slot))

        return StoreTimeSlotService(
            storeTimeSlotRepository = storeTimeSlotRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            storeRepository = mock(StoreRepository::class.java),
            clock = clock,
        )
    }

    private fun fixture(): Fixture {
        val store = Store(
            id = UUID.randomUUID(),
            name = "store",
            type = StoreType.FESTIVAL,
            host = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "host"),
            timeLimit = 120,
        )
        val currentSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = store,
            startTime = now.minusHours(1),
            endTime = now.plusHours(1),
        )
        val oldSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = store,
            startTime = now.minusHours(4),
            endTime = now.minusHours(2),
        )
        val currentTable = StoreTable(
            id = UUID.randomUUID(),
            store = store,
            tableNumber = 1,
            status = StoreTableStatus.OCCUPIED,
        )
        val oldTable = StoreTable(
            id = UUID.randomUUID(),
            store = store,
            tableNumber = 2,
            status = StoreTableStatus.OCCUPIED,
        )
        val currentSession = TableSession(
            id = UUID.randomUUID(),
            table = currentTable,
            timeSlot = currentSlot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusMinutes(20),
            expiresAt = now.plusMinutes(100),
        )
        val expiredCurrentSession = TableSession(
            id = UUID.randomUUID(),
            table = currentTable,
            timeSlot = currentSlot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusMinutes(130),
            expiresAt = now.minusMinutes(1),
        )
        val oldSession = TableSession(
            id = UUID.randomUUID(),
            table = oldTable,
            timeSlot = oldSlot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusHours(3),
            expiresAt = now.plusMinutes(10),
        )
        val currentOrder = orderWithOneItem(currentSession, currentSlot, "current")
        val oldOrder = orderWithOneItem(oldSession, oldSlot, "old")

        return Fixture(
            store = store,
            currentSlot = currentSlot,
            currentTable = currentTable,
            oldTable = oldTable,
            currentSession = currentSession,
            expiredCurrentSession = expiredCurrentSession,
            oldSession = oldSession,
            currentOrder = currentOrder,
            oldOrder = oldOrder,
        )
    }

    private fun orderWithOneItem(session: TableSession, slot: StoreTimeSlot, menuName: String): Order {
        val category = StoreMenuCategory(name = "food", store = session.table.store)
        val menu = StoreMenu(
            id = UUID.randomUUID(),
            category = category,
            store = session.table.store,
            name = menuName,
            salePrice = BigDecimal("10000"),
        )
        val order = Order(
            id = UUID.randomUUID(),
            session = session,
            timeSlot = slot,
            orderedAt = now,
            status = OrderStatus.CONFIRMED,
            commitId = UUID.randomUUID(),
            cartVersion = 1,
            sessionOrderSequence = 1,
        )
        order.addOrderItem(
            OrderItem(
                id = UUID.randomUUID(),
                order = order,
                menu = menu,
                quantity = 1,
                price = BigDecimal("10000"),
                name = menuName,
                status = OrderItemStatus.READY,
            )
        )
        return order
    }

    private data class Fixture(
        val store: Store,
        val currentSlot: StoreTimeSlot,
        val currentTable: StoreTable,
        val oldTable: StoreTable,
        val currentSession: TableSession,
        val expiredCurrentSession: TableSession,
        val oldSession: TableSession,
        val currentOrder: Order,
        val oldOrder: Order,
    )
}
