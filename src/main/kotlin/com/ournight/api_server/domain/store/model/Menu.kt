package com.ournight.api_server.domain.store.domain

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.LocalDateTime
import java.util.UUID

enum class MenuCategory {
	FOOD,
	DRINK,
	DESSERT,
	ETC
}

enum class MenuStatus {
	ON_SALE,      // 판매 중
	SOLD_OUT,     // 품절
	NOT_AVAILABLE // 판매 불가
}

@Entity
@Table(name = "menus")
@EntityListeners(AuditingEntityListener::class)
class Menu(
	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", columnDefinition = "UUID")
	val id: UUID? = null,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "store_id", nullable = false, columnDefinition = "UUID")
	val store: Store,

	@Column(nullable = false)
	var name: String,

	@Column(nullable = false)
	var price: Int,

	@Column(length = 500)
	var description: String? = null,

	@Column(name = "image_url")
	var imageUrl: String? = null,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var category: MenuCategory,

	@Column(nullable = false)
	var sequence: Int = 0,

	@Column(name = "is_recommended", nullable = false)
	var isRecommended: Boolean = false,

	@Column(nullable = false)
	var quantity: Int = 0,

	@Column(name = "is_unlimited", nullable = false)
	var isUnlimited: Boolean = false,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var status: MenuStatus = MenuStatus.ON_SALE,

	@ManyToMany
	@JoinTable(
		name = "menu_badges",
		joinColumns = [JoinColumn(name = "menu_id", columnDefinition = "UUID")],
		inverseJoinColumns = [JoinColumn(name = "badge_id")]
	)
	var badges: MutableList<Badge> = mutableListOf(),

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	var createdAt: LocalDateTime? = null,

	@LastModifiedDate
	@Column(name = "updated_at", nullable = false)
	var updatedAt: LocalDateTime? = null
)

