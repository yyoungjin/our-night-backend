//package com.ournight.api_server.api.notification
//
//import com.ournight.api_server.domain.notification.service.SseNotificationService
//import org.assertj.core.api.Assertions.assertThat
//import org.junit.jupiter.api.DisplayName
//import org.junit.jupiter.api.Test
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.data.redis.connection.stream.MapRecord
//import org.springframework.data.redis.connection.stream.StreamRecords
//import org.springframework.data.redis.core.StringRedisTemplate
//import org.springframework.http.MediaType
//import org.springframework.test.web.servlet.MockMvc
//import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
//import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
//import java.time.Duration
//import java.util.UUID
//
//@SpringBootTest
//@AutoConfigureMockMvc
//class PosSseFunctionalTest : BaseIntegrationTest() {
//
//    @Autowired lateinit var mockMvc: MockMvc
//    @Autowired lateinit var sseNotificationService: SseNotificationService
//    @Autowired lateinit var redisTemplate: StringRedisTemplate
//
//    @Test
//    @DisplayName("[1.1 Security] 티켓은 1회용이며, 유효하지 않은 티켓은 거부된다")
//    fun validateOneTimeTicket() {
//        val storeId = UUID.randomUUID()
//        val ticket = sseNotificationService.createTicket(storeId)
//
//        // 1. 정상 접속 (성공)
//        mockMvc.perform(get("/api/notifications/pos/subscribe")
//            .param("ticket", ticket)
//            .accept(MediaType.TEXT_EVENT_STREAM))
//            .andExpect(status().isOk)
//
//        // 2. 재사용 시도 (실패 - 티켓 삭제됨)
//        mockMvc.perform(get("/api/notifications/pos/subscribe")
//            .param("ticket", ticket)
//            .accept(MediaType.TEXT_EVENT_STREAM))
//            .andExpect(status().is4xxClientError) // ExceptionHandler에 따라 400 or 401 or 500
//
//        // 3. 위조 티켓 시도 (실패)
//        mockMvc.perform(get("/api/notifications/pos/subscribe")
//            .param("ticket", "fake-ticket-123")
//            .accept(MediaType.TEXT_EVENT_STREAM))
//            .andExpect(status().is4xxClientError)
//    }
//
//    @Test
//    @DisplayName("[2.1 Replay] Last-Event-ID가 주어지면 놓친 이벤트를 재생한다")
//    fun replayMissingEvents() {
//        val storeId = UUID.randomUUID()
//        val streamKey = "notification:store:$storeId"
//
//        // Given: 과거 데이터 주입 (ID: 1700000000000-0, 1, 2)
//        // 실제 Redis Stream ID 생성을 위해 시간을 고정하거나 직접 문자열 지정
//        val msg1 = createMapRecord(streamKey, "ORDER", "Order1", "1700000000000-1")
//        val msg2 = createMapRecord(streamKey, "ORDER", "Order2", "1700000000000-2")
//        val msg3 = createMapRecord(streamKey, "ORDER", "Order3", "1700000000000-3")
//
//        redisTemplate.opsForStream<String, String>().add(msg1)
//        redisTemplate.opsForStream<String, String>().add(msg2)
//        redisTemplate.opsForStream<String, String>().add(msg3)
//
//        val ticket = sseNotificationService.createTicket(storeId)
//
//        // When: Last-Event-ID = 1700000000000-1 (첫번째 메시지 이후부터 주세요)
//        val result = mockMvc.perform(get("/api/notifications/pos/subscribe")
//            .param("ticket", ticket)
//            .header("Last-Event-ID", "1700000000000-1")
//            .accept(MediaType.TEXT_EVENT_STREAM))
//            .andExpect(status().isOk)
//            .andReturn()
//
//        // Then: 2번, 3번 메시지가 응답에 포함되어야 함 (SSE 포맷 파싱 검증)
//        val content = result.response.contentAsString
//
//        // 단순 문자열 포함 여부 확인 (정교한 파싱은 별도 유틸 필요)
//        assertThat(content).contains("id:1700000000000-2")
//        assertThat(content).contains("data:Order2")
//        assertThat(content).contains("id:1700000000000-3")
//        assertThat(content).contains("data:Order3")
//
//        // 1번은 포함되지 않아야 함
//        assertThat(content).doesNotContain("data:Order1")
//    }
//
//    @Test
//    @DisplayName("[2.2 Trimming] 만료된 ID 요청 시 RELOAD 신호를 보낸다")
//    fun sendReloadSignalWhenExpired() {
//        val storeId = UUID.randomUUID()
//        val streamKey = "notification:store:$storeId"
//
//        // Given: 아주 최신 데이터만 남기고 과거 데이터는 Trim 된 상황
//        val recentMsg = createMapRecord(streamKey, "Ping", "{}", "1700000000000-50")
//        redisTemplate.opsForStream<String, String>().add(recentMsg)
//
//        // Stream의 가장 오래된 ID가 50임.
//        // 근데 클라이언트는 아주 옛날 ID(10)를 요청함
//        val oldLastId = "1700000000000-10"
//        val ticket = sseNotificationService.createTicket(storeId)
//
//        // When
//        val result = mockMvc.perform(get("/api/notifications/pos/subscribe")
//            .param("ticket", ticket)
//            .header("Last-Event-ID", oldLastId)
//            .accept(MediaType.TEXT_EVENT_STREAM))
//            .andExpect(status().isOk)
//            .andReturn()
//
//        // Then
//        val content = result.response.contentAsString
//        assertThat(content).contains("event:RELOAD_REQUIRED")
//    }
//
//    private fun createMapRecord(key: String, type: String, payload: String, id: String? = null): MapRecord<String, String, String> {
//        val record = StreamRecords.newRecord()
//            .ofMap(mapOf("type" to type, "payload" to payload))
//            .withStreamKey(key)
//
//        return if (id != null) record.withId(org.springframework.data.redis.connection.stream.RecordId.of(id)) else record
//    }
//}