package com.ournight.api_server.domain.entity

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "stores")
class Store(
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	val id: Long? = null,

	@Column(nullable = false, length = 100)
	var name: String,

	@Column(length = 500)
	var description: String? = null,

	@Column(nullable = false, length = 200)
	var address: String,

	@Column(length = 20)
	var phone: String? = null,

	@Column(nullable = false)
	var isActive: Boolean = true,

	@Column(nullable = false, updatable = false)
	val createdAt: LocalDateTime = LocalDateTime.now(),

	@Column(nullable = false)
	var updatedAt: LocalDateTime = LocalDateTime.now()
) {
	@PreUpdate
	fun preUpdate() {
		updatedAt = LocalDateTime.now()
	}
}

