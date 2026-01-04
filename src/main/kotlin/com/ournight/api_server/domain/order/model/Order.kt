package com.ournight.api_server.domain.order.domain

import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import java.util.UUID

enum class OrderStatus {
	PENDING,   // 접수대기
	COOKING,   // 조리중
	SERVED,    // 완료
	CANCELED   // 취소
}

@Entity
@Table(name = "orders")
class Order(
	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", columnDefinition = "UUID")
	val id: UUID? = null,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "store_id", nullable = false, columnDefinition = "UUID")
	val store: Store,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "store_table_id", nullable = false, columnDefinition = "UUID")
	val storeTable: StoreTable,

	@Column(name = "depositor_name", nullable = false, length = 100)
	var depositorName: String,

	@Column(name = "request_note", length = 500)
	var requestNote: String? = null,

	@Column(name = "ordered_at", nullable = false)
	var orderedAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "completed_at")
	var completedAt: LocalDateTime? = null,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var status: OrderStatus = OrderStatus.PENDING,

	@Column(name = "created_at", nullable = false, updatable = false)
	@CreationTimestamp
	val createdAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "updated_at", nullable = false)
	@UpdateTimestamp
	var updatedAt: LocalDateTime = LocalDateTime.now()
)

