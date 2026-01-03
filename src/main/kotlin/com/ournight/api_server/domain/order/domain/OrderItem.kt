package com.ournight.api_server.domain.order.domain

import com.ournight.api_server.domain.store.domain.Menu
import jakarta.persistence.*
import java.util.UUID

@Entity
@Table(name = "order_items")
class OrderItem(
	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", columnDefinition = "UUID")
	val id: UUID? = null,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "order_id", nullable = false, columnDefinition = "UUID")
	val order: Order,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "menu_id", nullable = false, columnDefinition = "UUID")
	val menu: Menu,

	@Column(nullable = false)
	var quantity: Int,

	@Column(nullable = false)
	var price: Int,

	@Column(nullable = false, length = 100)
	var name: String
)

