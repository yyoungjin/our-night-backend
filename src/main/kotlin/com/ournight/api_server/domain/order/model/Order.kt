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

	@Column(name = "completed_at", nullable = false)
	@CreationTimestamp
	var completedAt: LocalDateTime = LocalDateTime.now(),

	@Column("total_amount")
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


	// 홀 스탭: 입금 확인 및 주문 확정
	fun confirmOrder() {
		if (this.status != OrderStatus.PAYMENT_REQUESTED && this.status != OrderStatus.PENDING_PAYMENT) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "입금 확인 전이거나 이미 확정된 주문입니다.")
		}

		this.status = OrderStatus.CONFIRMED

		this.orderItems.forEach { it.readyToCook() }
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

		// 이미 서빙된 항목이 있는지 체크 (요구사항 C: SERVED는 cancel 금지)
		val hasServedItem = this.orderItems.any { it.status == OrderItemStatus.SERVED }
		if (hasServedItem) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴가 있어 전체 취소가 불가능합니다. 개별 취소를 이용해주세요.")
		}

		// 하위 아이템 모두 취소 처리
		this.orderItems.forEach {
			if (it.status != OrderItemStatus.CANCELED) {
				it.cancel()
			}
		}

		this.status = OrderStatus.CANCELED
	}

}


