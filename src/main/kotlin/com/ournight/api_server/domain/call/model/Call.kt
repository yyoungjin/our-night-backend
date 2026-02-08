package com.ournight.api_server.domain.call.model

import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.domain.StoreTable
import jakarta.persistence.*
import java.time.LocalDateTime
import java.util.UUID

enum class CallStatus {
    PENDING, // 호출 됨 (알림 울림)
    IN_PROGRESS, // 직원이 가는 중
    COMPLETED // 처리 완료
}


// 1. Host가 정의하는 호출 옵션 (메타데이터)
@Entity
class CallOption(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    val store: Store,

    var name: String, // 예: "물 주세요", "직원 호출", "앞치마"

    var isActive: Boolean = true // Host가 잠시 숨길 수 있도록
) {
    fun update(name: String, isActive: Boolean) {
        this.name = name
        this.isActive = isActive
    }
}

// 2. Customer가 실제로 보낸 호출 요청
@Entity
class CallRequest(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "table_id")
    val table: StoreTable,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "call_option_id")
    val callOption: CallOption, // 어떤 옵션을 선택했는지 연결

    @Enumerated(EnumType.STRING)
    var status: CallStatus = CallStatus.PENDING, // 대기중, 처리완료 등

    val createdAt: LocalDateTime = LocalDateTime.now()
) {
    fun accept() {
        if (this.status != CallStatus.PENDING) {
            throw IllegalStateException("대기 중인 호출만 수락할 수 있습니다.")
        }
        this.status = CallStatus.IN_PROGRESS
    }

    fun complete() {
        if (this.status != CallStatus.IN_PROGRESS) {
            throw IllegalStateException("진행 중인 호출만 완료할 수 있습니다.")
        }
        this.status = CallStatus.COMPLETED
    }

    fun changeStatus(newStatus: CallStatus) {
        // 간단한 유효성 검증 로직 예시
        if (this.status == CallStatus.COMPLETED) {
            throw IllegalStateException("이미 완료된 호출은 변경할 수 없습니다.")
        }
        this.status = newStatus
    }
}

