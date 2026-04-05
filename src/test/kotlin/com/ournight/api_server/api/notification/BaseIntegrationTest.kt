//package com.ournight.api_server.api.notification
//
//import org.springframework.boot.test.context.SpringBootTest
//import org.springframework.test.context.DynamicPropertyRegistry
//import org.springframework.test.context.DynamicPropertySource
//import org.testcontainers.containers.GenericContainer
//import org.testcontainers.junit.jupiter.Container
//import org.testcontainers.junit.jupiter.Testcontainers
//import org.testcontainers.utility.DockerImageName
//
//@SpringBootTest
//@Testcontainers
//abstract class BaseIntegrationTest {
//
//    companion object {
//        @Container
//        val redisContainer = GenericContainer(DockerImageName.parse("redis:7.0"))
//            .withExposedPorts(6379)
//
//        @JvmStatic
//        @DynamicPropertySource
//        fun redisProperties(registry: DynamicPropertyRegistry) {
//            registry.add("spring.data.redis.host", redisContainer::getHost)
//            registry.add("spring.data.redis.port", redisContainer::getFirstMappedPort)
//        }
//    }
//}