//package com.ournight.api_server.api.notification
//
//import org.assertj.core.api.Assertions.assertThat
//import org.junit.jupiter.api.DisplayName
//import org.junit.jupiter.api.Test
//import org.springframework.beans.factory.annotation.Autowired
//import org.springframework.beans.factory.annotation.Qualifier
//import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
//
//class ConcurrencyConfigurationTest : BaseIntegrationTest() {
//
//    @Autowired
//    @Qualifier("redisStreamTaskExecutor")
//    lateinit var streamExecutor: ThreadPoolTaskExecutor
//
//    @Test
//    @DisplayName("[3.1 Isolation] Redis Stream용 별도 스레드 풀이 올바르게 설정되어야 한다")
//    fun checkThreadPoolIsolation() {
//        // 1. Thread Name Prefix 확인
//        assertThat(streamExecutor.threadNamePrefix).isEqualTo("redis-stream-sub-")
//
//        // 2. Pool Size 확인 (Configuration 값과 일치하는지)
//        assertThat(streamExecutor.corePoolSize).isEqualTo(64)
//        assertThat(streamExecutor.maxPoolSize).isEqualTo(100)
//    }
//
//    @Test
//    @DisplayName("[3.1 Isolation] 실제 Task 실행 시 격리된 스레드에서 돌아가는지 확인")
//    fun verifyExecutionThread() {
//        // When: Executor에 작업 제출
//        val future = streamExecutor.submit<String> {
//            Thread.currentThread().name
//        }
//
//        // Then: 실행된 스레드 이름 검증
//        val threadName = future.get()
//        assertThat(threadName).startsWith("redis-stream-sub-")
//        assertThat(threadName).doesNotContain("http-nio") // 톰캣 스레드가 아니어야 함
//    }
//}