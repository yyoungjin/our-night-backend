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
	var version: Long = 0L
) {
	// 주문 확정 시 호출
	fun readyToCook() {
		if (this.status == OrderItemStatus.CANCELED) return

		if (this.status == OrderItemStatus.WAITING) {
			if (this.menu.requiresCooking) {
				// Case A: 조리 필요 -> 주방 스탭 화면(READY)으로 보냄
				this.status = OrderItemStatus.READY
			} else {
				// Case B: 조리 불필요(음료 등) -> 바로 서빙 대기(COOKED) 상태로 직행
				// 주방 스탭은 이 메뉴를 신경 쓸 필요 없이, 홀 스탭의 '서빙 대기' 목록에 바로 ㄸㅡ게
				this.status = OrderItemStatus.COOKED
			}
		}
	}

	// 취소 기능
	fun cancel() {
		if (this.status == OrderItemStatus.SERVED) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "이미 서빙된 메뉴는 취소할 수 없습니다.")
		}
		this.status = OrderItemStatus.CANCELED
	}

	// 주방: 조리 시작
	fun startCooking() {
		if (this.status != OrderItemStatus.READY) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리 대기 상태에서만 시작할 수 있습니다.")
		}
		this.status = OrderItemStatus.COOKING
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
		if (this.status != OrderItemStatus.COOKED) {
			throw BusinessException(ErrorCode.INVALID_ORDER_STATUS, "조리/준비 완료된 메뉴만 서빙 처리할 수 있습니다.")
		}
		this.status = OrderItemStatus.SERVED
	}

	// 상태 변경 헬퍼
	fun updateStatus(newStatus: OrderItemStatus) {
		this.status = newStatus
	}
}

