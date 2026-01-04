package com.ournight.api_server.domain.store.domain

import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime

@Entity
@Table(name = "badges")
class Badge(
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	val id: Long? = null,

	@Column(nullable = false, length = 100)
	var name: String,

	@Column(name = "store_id", nullable = false)
	var storeId: Long,

	@Column(nullable = false, length = 50)
	var color: String = "",

	@Column(name = "created_at", nullable = false, updatable = false)
	@CreationTimestamp
	val createdAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "updated_at", nullable = false)
	@UpdateTimestamp
	var updatedAt: LocalDateTime = LocalDateTime.now()
)

