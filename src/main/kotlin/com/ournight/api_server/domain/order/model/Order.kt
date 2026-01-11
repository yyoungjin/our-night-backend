package com.ournight.api_server.domain.order.domain

import com.ournight.api_server.domain.order.model.OrderItemStatus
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
	@CreationTimestamp
	var orderedAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "completed_at")
	var completedAt: LocalDateTime? = null,

	@Column("total_amount")
	var totalAmount: BigDecimal = BigDecimal.ZERO,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var status: OrderStatus = OrderStatus.PENDING_PAYMENT,

	@OneToMany(mappedBy = "order", cascade = [CascadeType.ALL], fetch = FetchType.LAZY, orphanRemoval = true)
	val orderItems: MutableList<OrderItem> = mutableListOf(),

	@Version
	var version: Long? = null

) {

	fun addOrderItem(item: OrderItem) {
		this.orderItems.add(item)
	}

	fun addOrderItems(items: List<OrderItem>) {
		this.orderItems.addAll(items)
	}


	fun approvePayment() {
		if (this.status != OrderStatus.PENDING_PAYMENT) {
			throw IllegalArgumentException("입금 대기 상태가 아닙니다.")
		}
		this.status = OrderStatus.CONFIRMED
	}

	fun markPaymentVerifying() {
		if (this.status != OrderStatus.PENDING_PAYMENT) {
			throw IllegalStateException("입금 대기 상태에서만 입금 확인 요청이 가능합니다.")
		}
		this.status = OrderStatus.PAYMENT_VERIFICATION
	}

	// 홀 스탭: 입금 확인 및 주문 확정
	fun confirmOrder() {
		if (this.status != OrderStatus.PAYMENT_VERIFICATION && this.status != OrderStatus.PENDING_PAYMENT) {
			throw IllegalStateException("입금 확인 전이거나 이미 확정된 주문입니다.")
		}
		this.status = OrderStatus.CONFIRMED

		this.orderItems.forEach { it.readyToCook() }
	}

	// 시스템: 전체 서빙 완료 체크
	fun checkAndCompleteOrder() {
		val activeItems = this.orderItems.filter { it.status != OrderItemStatus.CANCELED }

		if (activeItems.isEmpty()) {
			this.status = OrderStatus.CANCELLED
			return
		}

		// 취소되지 않은 모든 아이템이 서빙 완료되었는지 확인
		val allServed = activeItems.all { it.status == OrderItemStatus.SERVED }

		if (allServed) {
			this.status = OrderStatus.COMPLETED
			this.completedAt = LocalDateTime.now()
		}
	}
}

