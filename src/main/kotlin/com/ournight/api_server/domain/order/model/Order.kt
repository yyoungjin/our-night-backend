package com.ournight.api_server.domain.order.domain

import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.order.model.OrderStatus
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(
	name = "orders",
	uniqueConstraints = [
		// (table_id, commit_id) 조합은 유일해야 함 -> DB 레벨 멱등성 보장
		UniqueConstraint(name = "uk_order_commit", columnNames = ["store_table_id", "commit_id"])
	]
)
class Order(
	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", columnDefinition = "UUID")
	val id: UUID? = null,

	@Version
	@Column(nullable = false)
	var version: Long = 0L,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "store_id", nullable = false, columnDefinition = "UUID")
	val store: Store,

	@Column(name = "user_id", nullable = false, columnDefinition = "UUID")
	val userId: UUID,

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "store_table_id", nullable = false, columnDefinition = "UUID")
	val storeTable: StoreTable,

	@Column(name = "ordered_at", nullable = false)
	@CreationTimestamp
	var orderedAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "completed_at", nullable = true)
	var completedAt: LocalDateTime = LocalDateTime.now(),

	@Column(name="total_amount")
	var totalAmount: BigDecimal = BigDecimal.ZERO,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var status: OrderStatus = OrderStatus.PENDING_PAYMENT,

	@OneToMany(mappedBy = "order", cascade = [CascadeType.ALL], fetch = FetchType.LAZY, orphanRemoval = true)
	val orderItems: MutableList<OrderItem> = mutableListOf(),

	@Column(name = "commit_id", nullable = false, columnDefinition = "UUID")
	val commitId: UUID,

	@Column(name = "cart_version", nullable = false)
	val cartVersion: Int,

	@Column(name = "table_order_sequence", nullable = false)
	val tableOrderSequence: Int

) {
	// 손님: cart
	fun addOrderItem(item: OrderItem) {
		this.orderItems.add(item)
		this.totalAmount = this.totalAmount.add(item.price.multiply(BigDecimal(item.quantity)))
	}


	//손님: 입금 확인 요청
	fun markPaymentVerifying() {
		if (this.status != OrderStatus.PENDING_PAYMENT) {
			throw IllegalStateException("입금 대기 상태에서만 입금 확인 요청이 가능합니다.")
		}
		this.status = OrderStatus.PAYMENT_REQUESTED
	}

	fun confirm() {
		this.status = OrderStatus.CONFIRMED
	}

	// 시스템: 전체 서빙 완료 체크
	fun checkAndCompleteOrder() {
		val activeItems = this.orderItems.filter { it.status != OrderItemStatus.CANCELED }

		if (activeItems.isEmpty()) {
			this.status = OrderStatus.CANCELED
			return
		}

		// 취소되지 않은 모든 아이템이 서빙 완료되었는지 확인
		val allServed = activeItems.all { it.status == OrderItemStatus.SERVED }

		if (allServed) {
			this.status = OrderStatus.COMPLETED
			this.completedAt = LocalDateTime.now()
		}
	}

	// 주문 전체 취소
	fun cancel() {
		if (this.status == OrderStatus.COMPLETED) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 완료된 주문입니다.")
		}
		this.status = OrderStatus.CANCELED
	}

	internal fun attachItem(item: OrderItem) {
		this.orderItems.add(item)
	}

	fun recomputeTotalAmount() {
		this.totalAmount = this.orderItems
			.filter { it.status != OrderItemStatus.CANCELED }
			.fold(BigDecimal.ZERO) { acc, it ->
				acc.add(it.price.multiply(BigDecimal(it.quantity)))
			}
	}

}


