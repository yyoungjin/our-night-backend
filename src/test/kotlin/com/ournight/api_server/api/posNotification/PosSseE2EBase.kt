//package com.ournight.api_server.api.posNotification
//
//import org.junit.jupiter.api.BeforeAll
//import org.springframework.test.context.DynamicPropertyRegistry
//import org.springframework.test.context.DynamicPropertySource
//import org.testcontainers.containers.GenericContainer
//import org.testcontainers.containers.PostgreSQLContainer
//import org.testcontainers.junit.jupiter.Container
//import org.testcontainers.junit.jupiter.Testcontainers
//
//@Testcontainers
//abstract class PosSseE2EBase {
//
//    companion object {
//        @Container @JvmStatic
//        val postgres = PostgreSQLContainer<Nothing>("postgres:16-alpine").apply {
//            withDatabaseName("testdb")
//            withUsername("test")
//            withPassword("test")
//        }
//
//        @Container @JvmStatic
//        val redis = GenericContainer<Nothing>("redis:7-alpine").apply {
//            withExposedPorts(6379)
//        }
//
//        @DynamicPropertySource
//        @JvmStatic
//        fun props(reg: DynamicPropertyRegistry) {
//            reg.add("spring.datasource.url") { postgres.jdbcUrl }
//            reg.add("spring.datasource.username") { postgres.username }
//            reg.add("spring.datasource.password") { postgres.password }
//
//            reg.add("spring.data.redis.host") { redis.host }
//            reg.add("spring.data.redis.port") { redis.getMappedPort(6379) }
//
//            reg.add("spring.jpa.hibernate.ddl-auto") { "create-drop" }
//        }
//    }
//}