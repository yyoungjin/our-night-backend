package com.ournight.api_server.domain.order.domain

import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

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

	@Column(name = "user_id", nullable = false, columnDefinition = "UUID")
	val userId: UUID,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "store_table_id", nullable = false, columnDefinition = "UUID")
	val storeTable: StoreTable,

	@Column(name = "request_note", length = 500)
	var requestNote: String? = null,

	@Column(name = "ordered_at", nullable = false)
	var orderedAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "completed_at")
	var completedAt: LocalDateTime? = null,

	@Column("total_amount")
	var totalAmount: BigDecimal = BigDecimal.ZERO,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var status: OrderStatus = OrderStatus.PENDING_PAYMENT,

	@OneToMany(mappedBy = "order", cascade = [CascadeType.ALL], fetch = FetchType.LAZY, orphanRemoval = true)
	val orderItems: MutableList<OrderItem> = mutableListOf()

) {

	fun addOrderItem(item: OrderItem) {
		this.orderItems.add(item)
	}

	fun approvePayment() {
		if (this.status != OrderStatus.PENDING_PAYMENT) {
			throw IllegalArgumentException("입금 대기 상태가 아닙니다.")
		}
		this.status = OrderStatus.CONFIRMED
	}
}

