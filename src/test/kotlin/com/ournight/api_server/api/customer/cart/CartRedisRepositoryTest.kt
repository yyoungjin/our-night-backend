//package com.ournight.api_server.api.customer.cart
//
//import com.ournight.api_server.domain.order.repository.CartRedisRepository
//import com.ournight.api_server.domain.order.service.CartServiceImpl
//import org.assertj.core.api.Assertions.assertThat
//import org.junit.jupiter.api.Test
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.test.context.DynamicPropertyRegistry
//import org.springframework.test.context.DynamicPropertySource
//import org.testcontainers.containers.GenericContainer
//import org.testcontainers.junit.jupiter.Container
//import org.testcontainers.junit.jupiter.Testcontainers
//import org.testcontainers.utility.DockerImageName
//import java.util.UUID
//import java.util.concurrent.CountDownLatch
//import java.util.concurrent.Executors
//import java.util.concurrent.atomic.AtomicLong
//
//@SpringBootTest
//@Testcontainers
//class CartIntegrationTest(
//    @Autowired val cartRedisRepository: CartRedisRepository,
//    @Autowired val cartServiceImpl: CartServiceImpl // [수정1] Service 주입 추가
//) {
//
//    companion object {
//        @Container
//        val redisContainer = GenericContainer(DockerImageName.parse("redis:alpine")).withExposedPorts(6379)
//
//        @DynamicPropertySource
//        @JvmStatic
//        fun redisProperties(registry: DynamicPropertyRegistry) {
//            registry.add("spring.data.redis.host") {redisContainer.host}
//            registry.add("spring.data.redis.port") {redisContainer.getMappedPort(6379)}
//        }
//    }
//
//    @Test
//    fun `순서가 뒤바뀌어도 증감 연산은 모두 누적되어 반영되어야 한다`() {
//        // given
//        val tableId = UUID.randomUUID()
//        val menuId = UUID.randomUUID()
//        val delta = 5
//
//        // 1. 최신 요청 (t=200)으로 수량 5개 추가
//        cartRedisRepository.modifyQuantity(tableId, menuId, delta, 200L)
//
//        // when
//        // 2. 과거 요청 (t=100)이 네트워크 지연으로 지금 도착함 (1개 추가)
//        cartRedisRepository.modifyQuantity(tableId, menuId, 1, 100L)
//
//        // then
//        val items = cartRedisRepository.getCartItems(tableId)
//
//        assertThat(items[menuId.toString()]).isEqualTo(6)
//    }
//
//
//    @Test
//    fun `과거의 삭제 요청은 무시되어야 한다`() {
//        // given
//        val tableId = UUID.randomUUID()
//        val menuId = UUID.randomUUID()
//
//        // 1. 최신 요청 (t=200)으로 아이템 담기
//        cartRedisRepository.modifyQuantity(tableId, menuId, 1, 200L)
//
//        // when
//        // 2. 과거의 삭제 요청 (t=100)이 늦게 도착함
//        cartRedisRepository.removeItem(tableId, menuId, 100L)
//
//        // then
//        // t=100은 t=200보다 과거이므로 삭제되면 안 됨 (Guard 작동 확인)
//        val items = cartRedisRepository.getCartItems(tableId)
//        assertThat(items).isNotEmpty
//        assertThat(items[menuId.toString()]).isEqualTo(1)
//    }
//
//
//    @Test
//    fun `동시에 100명이 같은 메뉴를 1개씩 담으면 최종 수량은 100개여야 한다`() {
//        // given
//        val threadCount = 100
//        val executorService = Executors.newFixedThreadPool(32)
//        val latch = CountDownLatch(threadCount)
//
//        val tableId = UUID.randomUUID()
//        val menuId = UUID.randomUUID()
//        val storeId = UUID.randomUUID()
//
//        val fakeMenu = com.ournight.api_server.domain.order.repository.CachedMenuDto(
//            menuId = menuId,
//            name = "테스트 메뉴",
//            price = java.math.BigDecimal.valueOf(10000)
//        )
//        cartRedisRepository.cacheMenus(listOf(fakeMenu))
//
//        // 테스트용 타임스탬프 생성기 (동시 실행 시에도 순차적 시간 보장)
//        val timestampGenerator = AtomicLong(System.currentTimeMillis())
//
//        // when
//        for (i in 1..threadCount) {
//            executorService.submit {
//                try {
//                    // 각자 다른 requestId, 1ms씩이라도 증가하는 timestamp
//                    cartServiceImpl.addItemToCart(
//                        tableId = tableId,
//                        storeId = storeId,
//                        menuId = menuId,
//                        quantity = 1,
//                        requestId = UUID.randomUUID().toString(),
//                        clientTimestamp = timestampGenerator.incrementAndGet()
//                    )
//                } finally {
//                    latch.countDown()
//                }
//            }
//        }
//
//        latch.await() // 모든 스레드 종료 대기
//
//        // then
//        val cart = cartServiceImpl.getCart(tableId)
//
//        // 아이템이 하나라도 있는지 확인
//        assertThat(cart.items).isNotEmpty
//
//        // 해당 메뉴의 수량이 100개인지 확인
//        val cartItem = cart.items.find { it.menuId == menuId }
//        assertThat(cartItem).isNotNull
//        assertThat(cartItem!!.quantity).isEqualTo(100)
//    }
//
//    @Test
//    fun `삭제 요청보다 늦게 도착한 과거의 담기 요청은 좀비데이터 방지 로직에 의해 무시되어야 한다`() {
//        // given
//        val tableId = UUID.randomUUID()
//        val menuId = UUID.randomUUID()
//
//        // 1. [t=200] 사용자가 '삭제' 버튼을 누름 (먼저 서버 도착)
//        cartRedisRepository.removeItem(tableId, menuId, 200L)
//
//        // when
//        // 2. [t=100] 네트워크 지연으로 '담기(+1)' 요청이 삭제 후에 도착함
//        // Guard가 없다면 아이템이 되살아나서 수량이 1이 되겠지만,
//        // 이제는 'deleted:menuId'가 200L이므로 100L 요청은 무시되어야 함.
//        cartRedisRepository.modifyQuantity(tableId, menuId, 1, 100L)
//
//        // then
//        val items = cartRedisRepository.getCartItems(tableId)
//
//        // 좀비가 부활하지 않았으므로 비어있어야 함 (혹은 해당 메뉴가 없어야 함)
//        assertThat(items).isEmpty()
//    }
//
//    @Test
//    fun `전체 초기화(Clear) 이후에 도착한 과거의 담기 요청도 무시되어야 한다`() {
//        // given
//        val tableId = UUID.randomUUID()
//        val menuId = UUID.randomUUID()
//
//        // 1. [t=200] 전체 초기화
//        cartRedisRepository.clearCart(tableId, 200L)
//
//        // when
//        // 2. [t=100] 과거의 담기 요청 도착
//        cartRedisRepository.modifyQuantity(tableId, menuId, 1, 100L)
//
//        // then
//        val items = cartRedisRepository.getCartItems(tableId)
//        assertThat(items).isEmpty()
//    }
//
//    @Test
//    fun `삭제 이후에 생성된 '새로운' 담기 요청은 정상적으로 반영되어야 한다`() {
//        // given
//        val tableId = UUID.randomUUID()
//        val menuId = UUID.randomUUID()
//
//        // 1. [t=200] 삭제
//        cartRedisRepository.removeItem(tableId, menuId, 200L)
//
//        // when
//        // 2. [t=300] 삭제 후에 마음이 바뀌어 다시 담음 (정상적인 새 요청)
//        cartRedisRepository.modifyQuantity(tableId, menuId, 1, 300L)
//
//        // then
//        // 300 > 200 이므로 정상 반영되어야 함
//        val items = cartRedisRepository.getCartItems(tableId)
//        assertThat(items[menuId.toString()]).isEqualTo(1)
//    }
//}