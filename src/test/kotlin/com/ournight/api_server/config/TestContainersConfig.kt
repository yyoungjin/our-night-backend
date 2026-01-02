package com.ournight.api_server.config

import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName

@Testcontainers
abstract class TestContainersConfig {
	companion object {
		@Container
		@JvmStatic
		val postgresContainer: PostgreSQLContainer<*> = PostgreSQLContainer(DockerImageName.parse("postgres:18"))
			.withDatabaseName("testdb")
			.withUsername("test")
			.withPassword("test")
			.withReuse(true) // 컨테이너 재사용 (빠른 테스트)

		@JvmStatic
		@DynamicPropertySource
		fun configureProperties(registry: DynamicPropertyRegistry) {
			registry.add("spring.datasource.url") { postgresContainer.jdbcUrl }
			registry.add("spring.datasource.username") { postgresContainer.username }
			registry.add("spring.datasource.password") { postgresContainer.password }
			registry.add("spring.datasource.driver-class-name") { "org.postgresql.Driver" }
		}
	}
}

