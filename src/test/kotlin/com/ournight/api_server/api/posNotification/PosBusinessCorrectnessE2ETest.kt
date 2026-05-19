//package com.ournight.api_server.api.posNotification
//
//import com.fasterxml.jackson.databind.ObjectMapper
//import com.ournight.api_server.config.TestSecurityConfig
//import com.ournight.api_server.domain.call.model.CallOption
//import com.ournight.api_server.domain.call.repository.CallOptionRepository
//import com.ournight.api_server.domain.call.repository.CallRequestRepository
//import com.ournight.api_server.domain.notification.PosRole
//import com.ournight.api_server.domain.order.domain.Order
//import com.ournight.api_server.domain.order.domain.OrderItem
//import com.ournight.api_server.domain.order.model.OrderItemStatus
//import com.ournight.api_server.domain.order.model.OrderStatus
//import com.ournight.api_server.domain.order.repository.OrderItemRepository
//import com.ournight.api_server.domain.order.repository.OrderRepository
//import com.ournight.api_server.domain.store.dao.StoreMenuRepository
//import com.ournight.api_server.domain.store.dao.StoreRepository
//import com.ournight.api_server.domain.store.dao.StoreTableRepository
//import com.ournight.api_server.domain.store.domain.Store
//import com.ournight.api_server.domain.store.domain.StoreMenu
//import com.ournight.api_server.domain.store.domain.StoreTable
//import com.ournight.api_server.domain.store.domain.StoreType
//import com.ournight.api_server.domain.store.model.StoreTableStatus
//import com.ournight.api_server.domain.user.model.User
//import com.ournight.api_server.domain.user.repository.UserRepository
//import com.ournight.api_server.domain.venue.model.Venue
//import com.ournight.api_server.domain.venue.repository.VenueRepository
//import jakarta.persistence.EntityManager
//import okhttp3.MediaType.Companion.toMediaType
//import okhttp3.OkHttpClient
//import okhttp3.Request
//import okhttp3.RequestBody.Companion.toRequestBody
//import okhttp3.Response
//import okhttp3.sse.EventSource
//import okhttp3.sse.EventSourceListener
//import okhttp3.sse.EventSources
//import org.junit.jupiter.api.AfterEach
//import org.junit.jupiter.api.Assertions.*
//import org.junit.jupiter.api.Test
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.boot.test.web.server.LocalServerPort
//import org.springframework.context.annotation.Import
//import org.springframework.test.context.ActiveProfiles
//import org.springframework.transaction.PlatformTransactionManager
//import org.springframework.transaction.support.TransactionTemplate
//import java.math.BigDecimal
//import java.time.Duration
//import java.util.*
//import java.util.concurrent.LinkedBlockingQueue
//import java.util.concurrent.TimeUnit
//import org.springframework.data.redis.core.StringRedisTemplate
//
//@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
//@ActiveProfiles("test")
//@Import(TestSecurityConfig::class)
//class PosBusinessCorrectnessE2ETest : PosSseE2EBase() {
//
//    @LocalServerPort private var port: Int = 0
//
//    @Autowired lateinit var om: ObjectMapper
//    @Autowired lateinit var storeRepo: StoreRepository
//    @Autowired lateinit var tableRepo: StoreTableRepository
//    @Autowired lateinit var menuRepo: StoreMenuRepository
//    @Autowired lateinit var orderRepo: OrderRepository
//    @Autowired lateinit var orderItemRepo: OrderItemRepository
//    @Autowired lateinit var callOptionRepo: CallOptionRepository
//    @Autowired lateinit var callRequestRepo: CallRequestRepository
//    @Autowired lateinit var userRepo: UserRepository
//    @Autowired lateinit var venueRepo: VenueRepository
//    @Autowired lateinit var entityManager: EntityManager
//    @Autowired lateinit var transactionManager: PlatformTransactionManager
//    @Autowired lateinit var redisTemplate: StringRedisTemplate
//
//    private val http = OkHttpClient.Builder()
//        .readTimeout(Duration.ZERO)
//        .build()
//
//    private val opened = mutableListOf<SseClient>()
//
//    @AfterEach
//    fun closeAll() {
//        opened.forEach { it.close() }
//        opened.clear()
//    }
//
//    @AfterEach
//    fun tearDown() {
//        callRequestRepo.deleteAll()
//        callOptionRepo.deleteAll()
//        orderItemRepo.deleteAll()
//        orderRepo.deleteAll()
//        tableRepo.deleteAll()
//        menuRepo.deleteAll()
//        storeRepo.deleteAll()
//    }
//
//    // --- Logging Helper ---
//    private fun log(msg: String) = println("[TEST] $msg")
//
//    // --- SSE Client Wrapper ---
//    data class SseEvent(val id: String?, val name: String?, val data: String?)
//
//    inner class SseClient(private val role: String, http: OkHttpClient, req: Request) {
//        private val q = LinkedBlockingQueue<SseEvent>()
//        private val es: EventSource
//
//        init {
//            val factory = EventSources.createFactory(http)
//            es = factory.newEventSource(req, object : EventSourceListener() {
//                override fun onOpen(eventSource: EventSource, response: Response) {
//                    log("SSE Connected: $role")
//                }
//
//                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
//                    log("SSE Event [$role] type=$type data=$data")
//                    q.offer(SseEvent(id, type, data))
//                }
//
//                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
//                    val msg = "SSE Fail [$role]: ${t?.message} code=${response?.code}"
//                    log(msg)
//                    q.offer(SseEvent("FAIL", "FAIL", msg))
//                }
//            })
//        }
//
//        fun await(name: String, timeoutSec: Long = 10): SseEvent {
//            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec)
//            while (System.nanoTime() < deadline) {
//                val ev = q.poll(200, TimeUnit.MILLISECONDS) ?: continue
//                if (ev.name == name) return ev
//                if (ev.name == "FAIL") throw IllegalStateException("SSE Connection Failed: ${ev.data}")
//
//                // 다른 이벤트가 왔다면 로그에 남기고 계속 기다림 (순서가 뒤바뀔 수 있으므로)
//                log("SSE Skip [$role] expected=$name but got=${ev.name}")
//            }
//            throw AssertionError("Timeout waiting for event: $name. (Queue was empty or filled with other events)")
//        }
//
//        fun close() {
//            es.cancel()
//            log("SSE Closed: $role")
//        }
//    }
//
//    // --- HTTP Helpers ---
//
//    private fun baseUrl() = "http://localhost:$port"
//
//    private fun httpPost(path: String, json: String): Response {
//        log("POST $path body=$json")
//        val body = json.toRequestBody("application/json".toMediaType())
//        val req = Request.Builder().url(baseUrl() + path).post(body).build()
//        val res = http.newCall(req).execute()
//        log("POST Response: ${res.code}")
//        if (!res.isSuccessful) log("ERROR Body: ${res.peekBody(Long.MAX_VALUE).string()}")
//        return res
//    }
//
//    private fun httpPatch(path: String): Response {
//        log("PATCH $path")
//        val req = Request.Builder().url(baseUrl() + path)
//            .patch("{}".toRequestBody("application/json".toMediaType()))
//            .build()
//        val res = http.newCall(req).execute()
//        log("PATCH Response: ${res.code}")
//        if (!res.isSuccessful) log("ERROR Body: ${res.peekBody(Long.MAX_VALUE).string()}")
//        return res
//    }
//
//    private fun httpGet(path: String): Response {
//        val req = Request.Builder().url(baseUrl() + path).get().build()
//        return http.newCall(req).execute()
//    }
//
//    private fun issueTicket(storeId: UUID): String {
//        val res = httpGet("/api/pos/$storeId/notifications/ticket")
//        res.use {
//            assertEquals(200, it.code)
//            val node = om.readTree(it.body!!.string())
//            return node["ticket"].asText()
//        }
//    }
//
//    private fun subscribe(storeId: UUID, role: PosRole, ticket: String): SseClient {
//        val url = "${baseUrl()}/api/pos/$storeId/notifications/subscribe/${role.name}?ticket=$ticket"
//        val req = Request.Builder().url(url).build()
//        val client = SseClient(role.name, http, req)
//        opened += client
//        return client
//    }
//
//    // --- Fixture ---
//
//    data class Seed(
//        val storeId: UUID, val venueId: UUID, val tableId: UUID,
//        val optionId: UUID, val orderId: UUID, val orderItemId: UUID
//    )
//
//    private fun seed(): Seed {
//        log("🌱 데이터 시딩 시작...")
//        val t = TransactionTemplate(transactionManager)
//
//        return try {
//            val data = t.execute {
//                val testUserId = TestSecurityConfig.TEST_USER_ID
//                    ?: throw IllegalStateException("❌ TEST_USER_ID가 null입니다.")
//
//                // 1. 기초 데이터 저장
//                val host = userRepo.findAll().firstOrNull { it.kakaoId == 1241243430L }
//                    ?: userRepo.save(User(id = testUserId, kakaoId = 1241243430L, nickname = "테스트유저"))
//
//                val venue = venueRepo.save(Venue(name = "hanyang cse"))
//                val store = storeRepo.save(Store(name = "우리밤 포차", type = StoreType.FESTIVAL, host = host, venue = venue, bankName = "우리", accountNumber = "123"))
//                val table = tableRepo.save(StoreTable(store = store, tableNumber = 1, capacity = 4, status = StoreTableStatus.OCCUPIED))
//
//                // 2. 메뉴 및 옵션
//                val menu = menuRepo.save(StoreMenu(store = store, name = "김치찌개", salePrice = BigDecimal("15000"), requiresCooking = true))
//                val option = callOptionRepo.save(CallOption(store = store, name = "물 주세요", isActive = true))
//
//                // 3. 주문 생성
//                val order = Order(
//                    store = store,
//                    userId = testUserId,
//                    storeTable = table,
//                    status = OrderStatus.PENDING_PAYMENT,
//                    commitId = UUID.randomUUID(),
//
//                ).apply { totalAmount = BigDecimal("15000") }
//
//                val item = OrderItem(
//                    order = order, menu = menu, quantity = 1, price = BigDecimal("15000"),
//                    name = "김치찌개", status = OrderItemStatus.WAITING
//                )
//                order.addOrderItem(item)
//
//                //  save가 반환한 객체를 사용해야 합니다.
//                val savedOrder = orderRepo.save(order)
//
//                // DB 반영 (ID 확정)
//                entityManager.flush()
//
//                // savedOrder에서 직접 ID를 추출합니다.
//                val finalOrderId = savedOrder.id ?: throw IllegalStateException("order.id is null")
//                val finalItemId = savedOrder.orderItems.firstOrNull()?.id ?: throw IllegalStateException("item.id is null")
//
//                log("✅ 시딩 데이터 확정: Order($finalOrderId), Item($finalItemId)")
//
//                val tableOccupantsKey = "table_occupants:${table.id}"
//                val userCurrentTableKey = "user_current_table:$testUserId"
//
//                // 120분(Store의 timeLimit) 동안 세션 유지되도록 설정
//                val duration = java.time.Duration.ofMinutes(store.timeLimit.toLong())
//
//                redisTemplate.opsForSet().add(tableOccupantsKey, testUserId.toString())
//                redisTemplate.expire(tableOccupantsKey, duration)
//
//                redisTemplate.opsForValue().set(userCurrentTableKey, table.id.toString(), duration)
//
//                log("✅ Redis 권한 주입 성공: $tableOccupantsKey 에 $testUserId 등록 완료")
//
//                Seed(
//                    storeId = store.id!!,
//                    venueId = venue.id!!,
//                    tableId = table.id!!,
//                    optionId = option.id!!,
//                    orderId = finalOrderId, // 검증된 ID 사용
//                    orderItemId = finalItemId // 검증된 ID 사용
//                )
//            }!!
//            entityManager.clear()
//            log("🚀 시딩 완료!")
//            data
//        } catch (e: Exception) {
//            log("❌ 시딩 실패: ${e.message}")
//            throw e
//        }
//    }
//
//    // --- Tests ---
//
//    @Test
//    fun hall_should_get_customer_call_and_resolved() {
//        val s = seed()
//        val hall = subscribe(s.storeId, PosRole.HALL, issueTicket(s.storeId))
//        hall.await("connect")
//
//        // 1. 고객 호출
//        httpPost("/api/customer/calls", """{"tableId":"${s.tableId}","optionId":"${s.optionId}"}""")
//            .use { assertEquals(201, it.code) }
//
//        val callEv = hall.await("CUSTOMER_CALL")
//        val reqId = om.readTree(callEv.data)["requestId"].asText()
//
//        // 2. 접수 및 완료
//        httpPatch("/api/pos/${s.storeId}/hall/calls/$reqId/accept").use { assertEquals(204, it.code) }
//        httpPatch("/api/pos/${s.storeId}/hall/calls/$reqId/complete").use { assertEquals(204, it.code) }
//
//        val resolved = hall.await("CUSTOMER_CALL_RESOLVED")
//        assertNotNull(resolved.id)
//    }
//
//    @Test
//    fun confirm_should_publish_hall_payment_resolved_and_kitchen_cook() {
//        val s = seed()
//        val hall = subscribe(s.storeId, PosRole.HALL, issueTicket(s.storeId))
//        val kitchen = subscribe(s.storeId, PosRole.KITCHEN, issueTicket(s.storeId))
//        hall.await("connect"); kitchen.await("connect")
//
//        // 주문 확정 (WAITING -> READY) -> 이벤트 발생
//        httpPost("/api/pos/${s.storeId}/hall/orders/${s.orderId}/confirm", "{}")
//            .use { assertEquals(200, it.code) }
//
//        // 홀: 입금 확인 완료 이벤트
//        val hallEv = hall.await("HALL_PAYMENT_RESOLVED")
//        assertNotNull(hallEv.id)
//
//        // 주방: 조리 요청 이벤트
//        val kitchenEv = kitchen.await("KITCHEN_COOK")
//        assertNotNull(kitchenEv.id)
//    }
//
//    @Test
//    fun complete_cook_should_publish_kitchen_resolved_and_hall_serve() {
//        val s = seed()
//        val hall = subscribe(s.storeId, PosRole.HALL, issueTicket(s.storeId))
//        val kitchen = subscribe(s.storeId, PosRole.KITCHEN, issueTicket(s.storeId))
//        hall.await("connect"); kitchen.await("connect")
//
//        // 1. 주문 확정 (필수: WAITING -> READY)
//        httpPost("/api/pos/${s.storeId}/hall/orders/${s.orderId}/confirm", "{}")
//            .use { assertEquals(200, it.code) }
//
//        // 이전 이벤트 소비 (큐 비우기)
//        hall.await("HALL_PAYMENT_RESOLVED")
//        kitchen.await("KITCHEN_COOK")
//
//        // 2. 조리 시작 및 완료
//        httpPatch("/api/pos/${s.storeId}/kitchen/order-items/${s.orderItemId}/start")
//            .use { assertEquals(200, it.code) }
//
//        httpPatch("/api/pos/${s.storeId}/kitchen/order-items/${s.orderItemId}/complete")
//            .use { assertEquals(200, it.code) }
//
//        // 3. 이벤트 검증
//        val kEv = kitchen.await("KITCHEN_COOK_RESOLVED")
//        assertNotNull(kEv.id)
//
//        val hEv = hall.await("HALL_SERVE")
//        assertNotNull(hEv.id)
//    }
//
//    @Test
//    fun complete_serve_should_publish_hall_serve_resolved() {
//        val s = seed()
//        val hall = subscribe(s.storeId, PosRole.HALL, issueTicket(s.storeId))
//        hall.await("connect")
//
//        // 시나리오 진행
//        httpPost("/api/pos/${s.storeId}/hall/orders/${s.orderId}/confirm", "{}").close()
//        httpPatch("/api/pos/${s.storeId}/kitchen/order-items/${s.orderItemId}/start").close()
//        httpPatch("/api/pos/${s.storeId}/kitchen/order-items/${s.orderItemId}/complete").close()
//
//        // 500 에러가 발생하던 지점
//        httpPatch("/api/pos/${s.storeId}/hall/orders/${s.orderId}/items/${s.orderItemId}/serve")
//            .use { assertEquals(200, it.code) }
//
//        val ev = hall.await("HALL_SERVE_RESOLVED")
//        assertNotNull(ev.id)
//    }
//
//    @Test
//    fun payment_verification_should_publish_hall_payment() {
//        val s = seed()
//        val hall = subscribe(s.storeId, PosRole.HALL, issueTicket(s.storeId))
//        hall.await("connect")
//
//        httpPost("/api/customer/orders/${s.orderId}/payment-verification", "{}")
//            .use { assertEquals(200, it.code) }
//
//        val ev = hall.await("HALL_PAYMENT")
//        assertNotNull(ev.id)
//    }
//}