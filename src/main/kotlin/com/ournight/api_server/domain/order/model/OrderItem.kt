package com.ournight.api_server.domain.order.domain

import com.ournight.api_server.domain.order.model.OrderItemStatus
import com.ournight.api_server.domain.store.domain.StoreMenu
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import jakarta.persistence.*
import java.math.BigDecimal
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
	@JoinColumn(name = "store_menu_id", nullable = false, columnDefinition = "UUID")
	val menu: StoreMenu,

	@Column(nullable = false)
	var quantity: Int,

	@Column(nullable = false)
	var price: BigDecimal,

	@Column(nullable = false, length = 100)
	var name: String,

	@Enumerated(EnumType.STRING)
	var status: OrderItemStatus = OrderItemStatus.WAITING,

	@Version
	@Column(nullable = false)
	var version: Long = 0L,


	@Column(name = "line_group_id", nullable = false, columnDefinition = "UUID") // 부분 qty 감소하는 경우를 위해
	val lineGroupId: UUID = UUID.randomUUID()
) {

	fun paymentConfirmed(nextStatus: OrderItemStatus) {
		if (this.status == OrderItemStatus.CANCELED) return
		this.status = nextStatus
	}

	// 취소 기능
	fun cancel() {
		if (this.status == OrderItemStatus.SERVED) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴는 취소할 수 없습니다.")
		}
		this.status = OrderItemStatus.CANCELED
		this.quantity = 0
	}

	fun cancelQuantity(cancelQty: Int) {
		if (cancelQty <= 0) return

		if (this.status == OrderItemStatus.SERVED) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴는 취소할 수 없습니다.")
		}
		if (this.status == OrderItemStatus.CANCELED) return

		if (cancelQty > this.quantity) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "취소 수량이 주문 수량보다 큽니다.")
		}

		val remainQty = this.quantity - cancelQty

		// 1) 취소 라인 생성 (같은 lineGroupId로 묶기)
		val canceled = OrderItem(
			order = this.order,
			menu = this.menu,
			quantity = cancelQty,
			price = this.price,
			name = this.name,
			status = OrderItemStatus.CANCELED,
			lineGroupId = this.lineGroupId
		)

		// 2) Order에 라인만 추가
		this.order.attachItem(canceled)

		// 3) 원본 라인 업데이트
		if (remainQty == 0) {
			this.status = OrderItemStatus.CANCELED
			this.quantity = 0
		} else {
			this.quantity = remainQty
		}

		// 4) totalAmount는 항상 재계산으로 정합성 확보
		this.order.recomputeTotalAmount()

		// 5) 주문 완료 여부도 재평가 (남은 active item이 없으면 order cancel)
		this.order.checkAndCompleteOrder()
	}

	// 주방: 조리 완료
	fun completeCooking() {
		if (this.status != OrderItemStatus.COOKING) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리 중인 메뉴만 완료 처리할 수 있습니다.")
		}
		this.status = OrderItemStatus.COOKED
	}

	// 홀: 서빙 완료
	fun completeServing() {
		this.status = OrderItemStatus.SERVED
	}

	// 상태 변경 헬퍼
	fun updateStatus(newStatus: OrderItemStatus) {
		this.status = newStatus
	}
}

