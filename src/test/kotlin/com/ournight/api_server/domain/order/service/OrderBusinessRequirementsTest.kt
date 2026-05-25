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
import com.ournight.api_server.domain.pass.model.Pass
import com.ournight.api_server.domain.pass.model.PassStatus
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
        val fixture = fixture(currentSlotEndTime = now.minusMinutes(1))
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
    fun `cart order creation is blocked when the store has no active time slot`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(fixture.currentSession)

        val orderCreationService = orderCreationService(
            tableSessionRepository = tableSessionRepository,
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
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

        assertThat(exception.errorCode).isEqualTo(ErrorCode.ACTIVE_TIME_SLOT_NOT_FOUND)
    }

    @Test
    fun `cart order creation is blocked after the time slot end even when pass and session are still valid`() {
        val fixture = fixture()
        val endedSlot = StoreTimeSlot(
            id = UUID.randomUUID(),
            store = fixture.store,
            startTime = now.minusHours(3),
            endTime = now.minusMinutes(1),
        )
        val validSessionAfterSlotEnd = TableSession(
            id = UUID.randomUUID(),
            table = fixture.currentTable,
            timeSlot = endedSlot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusMinutes(30),
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(validSessionAfterSlotEnd)

        val orderCreationService = orderCreationService(
            tableSessionRepository = tableSessionRepository,
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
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

        assertThat(exception.errorCode).isEqualTo(ErrorCode.ACTIVE_TIME_SLOT_NOT_FOUND)
    }

    @Test
    fun `cart order creation is blocked when multiple time slots are active for the store`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(fixture.currentSession)

        val orderCreationService = orderCreationService(
            tableSessionRepository = tableSessionRepository,
            storeTimeSlotService = storeTimeSlotServiceReturningSlots(
                fixture.store,
                listOf(
                    fixture.currentSlot,
                    StoreTimeSlot(
                        id = UUID.randomUUID(),
                        store = fixture.store,
                        startTime = now.minusMinutes(30),
                        endTime = now.plusMinutes(30),
                    )
                )
            ),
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

        assertThat(exception.errorCode).isEqualTo(ErrorCode.MULTIPLE_ACTIVE_TIME_SLOTS)
    }

    @Test
    fun `cart order creation is blocked when the current slot pass is not orderable`() {
        val fixture = fixture()
        val user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "guest")
        val inactivePass = Pass(
            id = UUID.randomUUID(),
            user = user,
            timeSlot = fixture.currentSlot,
            status = PassStatus.INACTIVE,
            activatedAt = null,
            expiresAt = null,
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val passRepository = mock(PassRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(fixture.currentSession)
        `when`(passRepository.findByUserIdAndTimeSlotId(user.id!!, fixture.currentSlot.id!!))
            .thenReturn(inactivePass)

        val orderCreationService = orderCreationService(
            tableSessionRepository = tableSessionRepository,
            storeTimeSlotService = storeTimeSlotServiceReturning(fixture.currentSlot),
            passRepository = passRepository,
        )

        val exception = assertFailsWith<BusinessException> {
            orderCreationService.createOrderFromCart(
                tableId = fixture.currentTable.id!!,
                userId = user.id!!,
                commitId = UUID.randomUUID(),
                items = listOf(CartItem(menuId = UUID.randomUUID(), qty = 1)),
                cartVersion = 1,
            )
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.PASS_NOT_ORDERABLE)
    }

    @Test
    fun `cart order creation is blocked for every non orderable pass state`() {
        val fixture = fixture()
        val user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "guest")
        val cases = listOf(
            "inactive pass" to Pass(
                id = UUID.randomUUID(),
                user = user,
                timeSlot = fixture.currentSlot,
                status = PassStatus.INACTIVE,
                activatedAt = null,
                expiresAt = null,
            ),
            "expired status" to Pass(
                id = UUID.randomUUID(),
                user = user,
                timeSlot = fixture.currentSlot,
                status = PassStatus.EXPIRED,
                activatedAt = now.minusMinutes(90),
                expiresAt = now.plusMinutes(30),
            ),
            "activated but expired by time" to Pass(
                id = UUID.randomUUID(),
                user = user,
                timeSlot = fixture.currentSlot,
                status = PassStatus.ACTIVATED,
                activatedAt = now.minusMinutes(90),
                expiresAt = now.minusMinutes(1),
            ),
        )

        cases.forEach { (label, pass) ->
            val tableSessionRepository = mock(TableSessionRepository::class.java)
            val passRepository = mock(PassRepository::class.java)
            `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
                .thenReturn(fixture.currentSession)
            `when`(passRepository.findByUserIdAndTimeSlotId(user.id!!, fixture.currentSlot.id!!))
                .thenReturn(pass)

            val orderCreationService = orderCreationService(
                tableSessionRepository = tableSessionRepository,
                storeTimeSlotService = storeTimeSlotServiceReturning(fixture.currentSlot),
                passRepository = passRepository,
            )

            val exception = assertFailsWith<BusinessException>("case=$label") {
                orderCreationService.createOrderFromCart(
                    tableId = fixture.currentTable.id!!,
                    userId = user.id!!,
                    commitId = UUID.randomUUID(),
                    items = listOf(CartItem(menuId = UUID.randomUUID(), qty = 1)),
                    cartVersion = 1,
                )
            }

            assertThat(exception.errorCode).isEqualTo(ErrorCode.PASS_NOT_ORDERABLE)
        }
    }

    @Test
    fun `cart order creation is blocked when the current pass is not in the table session`() {
        val fixture = fixture()
        val user = User(id = UUID.randomUUID(), kakaoId = Instant.now().toEpochMilli(), nickname = "guest")
        val activePass = Pass(
            id = UUID.randomUUID(),
            user = user,
            timeSlot = fixture.currentSlot,
            status = PassStatus.ACTIVATED,
            activatedAt = now.minusMinutes(10),
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val passRepository = mock(PassRepository::class.java)
        val sessionParticipantRepository = mock(SessionParticipantRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(fixture.currentSession)
        `when`(passRepository.findByUserIdAndTimeSlotId(user.id!!, fixture.currentSlot.id!!))
            .thenReturn(activePass)
        `when`(sessionParticipantRepository.findBySessionIdAndPassId(fixture.currentSession.id!!, activePass.id!!))
            .thenReturn(null)

        val orderCreationService = orderCreationService(
            tableSessionRepository = tableSessionRepository,
            storeTimeSlotService = storeTimeSlotServiceReturning(fixture.currentSlot),
            passRepository = passRepository,
            sessionParticipantRepository = sessionParticipantRepository,
        )

        val exception = assertFailsWith<BusinessException> {
            orderCreationService.createOrderFromCart(
                tableId = fixture.currentTable.id!!,
                userId = user.id!!,
                commitId = UUID.randomUUID(),
                items = listOf(CartItem(menuId = UUID.randomUUID(), qty = 1)),
                cartVersion = 1,
            )
        }

        assertThat(exception.errorCode).isEqualTo(ErrorCode.FORBIDDEN_USER_IN_SESSION)
    }

    @Test
    fun `cart order creation is blocked when the session is closed`() {
        val fixture = fixture()
        val session = TableSession(
            id = UUID.randomUUID(),
            table = fixture.currentTable,
            timeSlot = fixture.currentSlot,
            status = SessionStatus.CLOSED,
            startedAt = now.minusMinutes(20),
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(session)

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

        assertThat(exception.errorCode).isEqualTo(ErrorCode.PASS_NOT_ORDERABLE)
    }

    @Test
    fun `cart order creation is blocked when the active session belongs to a previous time slot`() {
        val fixture = fixture()
        val previousSlotSession = TableSession(
            id = UUID.randomUUID(),
            table = fixture.currentTable,
            timeSlot = fixture.oldSlot,
            status = SessionStatus.ACTIVE,
            startedAt = now.minusMinutes(20),
            expiresAt = now.plusMinutes(60),
        )
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        `when`(tableSessionRepository.findActiveSessionByTableId(fixture.currentTable.id!!))
            .thenReturn(previousSlotSession)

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


    // 현재 active slot 주문만 보여주는 게 아니라 이전 slot이 끝났어도 session.status = ACTIVE면 사이드바 “이용 중”에 남아야 한다.
    @Test
    fun `active POS order summary keeps ended time slot sessions in use`() {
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
        assertThat(oldTable.itemCount).isEqualTo(1)
        assertThat(oldTable.timeOver).isTrue()
    }

    // 사이드바에서 과거 날짜/slot을 선택했을 때도, 그 slot에 아직 열린 세션이 있으면 “이용 중 테이블” 탭에서 보여야 한다.
    @Test
    fun `active POS order summary can be filtered to an ended slot with open sessions`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val issueRepository = mock(IssueRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.currentSession, fixture.oldSession))
        `when`(orderRepository.findBySessionIds(listOf(fixture.oldSession.id!!)))
            .thenReturn(listOf(fixture.oldOrder))
        `when`(issueRepository.findAllByStatusAndOrderIds(IssueStatus.EXECUTED, listOf(fixture.oldOrder.id!!)))
            .thenReturn(emptyList())

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = mock(OrderItemRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = issueRepository,
            storeTimeSlotService = storeTimeSlotServiceReturningSlots(
                fixture.store,
                listOf(fixture.currentSlot),
                listOf(fixture.oldSlot),
            ),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val response = service.listActiveTables(fixture.store.id!!, fixture.oldSlot.id!!)

        assertThat(response.timeSlotId).isEqualTo(fixture.oldSlot.id)
        assertThat(response.tables).hasSize(1)
        assertThat(response.tables.single().tableId).isEqualTo(fixture.oldTable.id)
        assertThat(response.tables.single().itemCount).isEqualTo(1)
        assertThat(response.tables.single().timeOver).isTrue()
    }

    // 현재 active timeslot이 아예 없어도 열린 session의 주문은 홀 주문서 목록에 보여야 한다.
    @Test
    fun `hall order list includes active session orders even when their time slot ended`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findHallOrdersPage(
                fixture.store.id!!,
                OrderStatus.CONFIRMED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderRepository.findItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = mock(OrderItemRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listHallOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.CONFIRMED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).hasSize(1)
        assertThat(result.items.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.items.single().tableId).isEqualTo(fixture.oldTable.id)
    }

    @Test
    fun `kitchen order list includes active session orders even when their time slot ended`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val orderItemRepository = mock(OrderItemRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findKitchenOrdersPage(
                fixture.store.id!!,
                OrderStatus.CONFIRMED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderItemRepository.findKitchenItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = orderItemRepository,
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listKitchenOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.CONFIRMED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).hasSize(1)
        assertThat(result.items.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.items.single().tableId).isEqualTo(fixture.oldTable.id)
    }

    @Test
    fun `serving queue includes active session items even when their time slot ended`() {
        val fixture = fixture()
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderItemRepository = mock(OrderItemRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderItemRepository.findAllServingPendingBySessionIds(
                fixture.store.id!!,
                listOf(fixture.oldSession.id!!),
                OrderStatus.CONFIRMED,
                listOf(OrderItemStatus.READY, OrderItemStatus.COOKED),
            )
        ).thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = mock(OrderRepository::class.java),
            orderItemRepository = orderItemRepository,
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.getServingPendingItems(fixture.store.id!!)

        assertThat(result).hasSize(1)
        assertThat(result.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.single().tableId).isEqualTo(fixture.oldTable.id)
    }

    @Test
    fun `payment queue includes active session orders even when their time slot ended`() {
        val fixture = fixture()
        fixture.oldOrder.status = OrderStatus.PENDING_PAYMENT
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findAllByStoreIdAndSessionIdAndStatuses(
                fixture.store.id!!,
                listOf(fixture.oldSession.id!!),
                listOf(OrderStatus.PENDING_PAYMENT, OrderStatus.PAYMENT_REQUESTED),
            )
        ).thenReturn(listOf(fixture.oldOrder))

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = mock(OrderItemRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.getPendingPaymentOrders(fixture.store.id!!)

        assertThat(result).hasSize(1)
        assertThat(result.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.single().tableId).isEqualTo(fixture.oldTable.id)
    }

    @Test
    fun `kitchen done tab shows completed active session orders with cooking items`() {
        val fixture = fixture()
        fixture.oldOrder.status = OrderStatus.COMPLETED
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val orderItemRepository = mock(OrderItemRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findKitchenOrdersPage(
                fixture.store.id!!,
                OrderStatus.COMPLETED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderItemRepository.findKitchenItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = orderItemRepository,
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listKitchenOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.COMPLETED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).hasSize(1)
        assertThat(result.items.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.items.single().items).hasSize(1)
        assertThat(result.items.single().items.single().requiresCooking).isTrue()
    }

    @Test
    fun `kitchen done tab hides completed active session orders without cooking items`() {
        val fixture = fixture()
        fixture.oldOrder.status = OrderStatus.COMPLETED
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val orderItemRepository = mock(OrderItemRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findKitchenOrdersPage(
                fixture.store.id!!,
                OrderStatus.COMPLETED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderItemRepository.findKitchenItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(emptyList())

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = orderItemRepository,
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listKitchenOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.COMPLETED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).isEmpty()
    }

    @Test
    fun `hall done tab shows completed active session orders`() {
        val fixture = fixture()
        fixture.oldOrder.status = OrderStatus.COMPLETED
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findHallOrdersPage(
                fixture.store.id!!,
                OrderStatus.COMPLETED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderRepository.findItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = mock(OrderItemRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listHallOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.COMPLETED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).hasSize(1)
        assertThat(result.items.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.items.single().status).isEqualTo(OrderStatus.COMPLETED)
    }

    @Test
    fun `kitchen in progress tab shows confirmed active session orders with cooking items`() {
        val fixture = fixture()
        fixture.oldOrder.status = OrderStatus.CONFIRMED
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)
        val orderItemRepository = mock(OrderItemRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findKitchenOrdersPage(
                fixture.store.id!!,
                OrderStatus.CONFIRMED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderItemRepository.findKitchenItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = orderItemRepository,
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listKitchenOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.CONFIRMED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).hasSize(1)
        assertThat(result.items.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.items.single().status).isEqualTo(OrderStatus.CONFIRMED)
        assertThat(result.items.single().items.single().requiresCooking).isTrue()
    }

    @Test
    fun `hall in progress tab shows confirmed active session orders`() {
        val fixture = fixture()
        fixture.oldOrder.status = OrderStatus.CONFIRMED
        val tableSessionRepository = mock(TableSessionRepository::class.java)
        val orderRepository = mock(OrderRepository::class.java)

        `when`(tableSessionRepository.findAllActiveSessionsWithParticipantsByStoreId(fixture.store.id!!))
            .thenReturn(listOf(fixture.oldSession))
        `when`(
            orderRepository.findHallOrdersPage(
                fixture.store.id!!,
                OrderStatus.CONFIRMED,
                emptyList(),
                listOf(fixture.oldSession.id!!),
                null,
                11,
            )
        ).thenReturn(listOf(fixture.oldOrder))
        `when`(orderRepository.findItemsByOrderIds(listOf(fixture.oldOrder.id!!)))
            .thenReturn(fixture.oldOrder.orderItems)

        val service = OrderQueryService(
            orderRepository = orderRepository,
            orderItemRepository = mock(OrderItemRepository::class.java),
            tableSessionRepository = tableSessionRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            issueRepository = mock(IssueRepository::class.java),
            storeTimeSlotService = storeTimeSlotServiceWithNoActiveSlot(fixture.store),
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )

        val result = service.listHallOrders(
            storeId = fixture.store.id!!,
            status = OrderStatus.CONFIRMED,
            cursor = null,
            limit = 10,
        )

        assertThat(result.items).hasSize(1)
        assertThat(result.items.single().orderId).isEqualTo(fixture.oldOrder.id)
        assertThat(result.items.single().status).isEqualTo(OrderStatus.CONFIRMED)
    }

    private fun orderCreationService(
        tableSessionRepository: TableSessionRepository,
        storeTimeSlotService: StoreTimeSlotService,
        passRepository: PassRepository = mock(PassRepository::class.java),
        sessionParticipantRepository: SessionParticipantRepository = mock(SessionParticipantRepository::class.java),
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
            passRepository = passRepository,
            sessionParticipantRepository = sessionParticipantRepository,
            eventPublisher = eventPublisher,
            tableSummaryEventFactory = tableSummaryEventFactory,
            sessionTimeResolver = sessionTimeResolver,
            clock = clock,
        )
    }

    private fun storeTimeSlotServiceReturning(slot: StoreTimeSlot): StoreTimeSlotService {
        return storeTimeSlotServiceReturningSlots(slot.store, listOf(slot))
    }

    private fun storeTimeSlotServiceReturningSlots(
        store: Store,
        slots: List<StoreTimeSlot>,
        additionalKnownSlots: List<StoreTimeSlot> = emptyList(),
    ): StoreTimeSlotService {
        val storeTimeSlotRepository = mock(StoreTimeSlotRepository::class.java)
        `when`(
            storeTimeSlotRepository.findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                store.id!!,
                now,
                now,
            )
        ).thenReturn(slots)

        (slots + additionalKnownSlots).forEach { slot ->
            `when`(storeTimeSlotRepository.findByIdAndStore_Id(slot.id!!, store.id!!))
                .thenReturn(slot)
        }

        return StoreTimeSlotService(
            storeTimeSlotRepository = storeTimeSlotRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            storeRepository = mock(StoreRepository::class.java),
            clock = clock,
        )
    }

    private fun storeTimeSlotServiceWithNoActiveSlot(store: Store): StoreTimeSlotService {
        val storeTimeSlotRepository = mock(StoreTimeSlotRepository::class.java)
        `when`(
            storeTimeSlotRepository.findAllByStore_IdAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                store.id!!,
                now,
                now,
            )
        ).thenReturn(emptyList())

        return StoreTimeSlotService(
            storeTimeSlotRepository = storeTimeSlotRepository,
            storeTableRepository = mock(StoreTableRepository::class.java),
            storeRepository = mock(StoreRepository::class.java),
            clock = clock,
        )
    }

    private fun fixture(
        currentSlotEndTime: LocalDateTime = now.plusHours(1),
    ): Fixture {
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
            endTime = currentSlotEndTime,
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
            oldSlot = oldSlot,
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
        val oldSlot: StoreTimeSlot,
        val currentSession: TableSession,
        val expiredCurrentSession: TableSession,
        val oldSession: TableSession,
        val currentOrder: Order,
        val oldOrder: Order,
    )
}
