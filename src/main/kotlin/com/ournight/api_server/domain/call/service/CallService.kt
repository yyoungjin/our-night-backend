package com.ournight.api_server.domain.call.service

import com.ournight.api_server.api.customer.dto.CustomerCallCreateRequest
import com.ournight.api_server.api.customer.dto.CustomerCallOptionResponse
import com.ournight.api_server.api.host.dto.CallOptionSaveRequest
import com.ournight.api_server.api.host.dto.HallCallRequestResponse
import com.ournight.api_server.domain.call.model.CallOption
import com.ournight.api_server.domain.call.model.CallRequest
import com.ournight.api_server.domain.call.model.CallStatus
import com.ournight.api_server.domain.call.repository.CallOptionRepository
import com.ournight.api_server.domain.call.repository.CallRequestRepository
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CallService(
    private val callOptionRepository: CallOptionRepository,
    private val callRequestRepository: CallRequestRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeRepository: StoreRepository
) {

    // --- Host(Hall) 전용 로직 ---

    @Transactional
    fun createCallOption(storeId: UUID, request: CallOptionSaveRequest) {
        val store = storeRepository.findByIdOrNull(storeId)
            ?: throw IllegalArgumentException("존재하지 않는 매장입니다.")

        val option = CallOption(
            store = store,
            name = request.name,
            isActive = request.isActive
        )
        callOptionRepository.save(option)
    }

    fun getActiveCallRequests(storeId: UUID): List<HallCallRequestResponse> {
        // 완료되지 않은(PENDING, IN_PROGRESS) 호출만 조회
        return callRequestRepository.findAllByStoreIdAndStatusNot(storeId, CallStatus.COMPLETED)
            .map { it.toHallResponse() }
    }

    @Transactional
    fun acceptCall(requestId: UUID) {
        val request = callRequestRepository.findByIdOrNull(requestId)
            ?: throw IllegalArgumentException("존재하지 않는 호출 요청입니다.")
        request.accept()
    }

    @Transactional
    fun completeCall(requestId: UUID) {
        val request = callRequestRepository.findByIdOrNull(requestId)
            ?: throw IllegalArgumentException("존재하지 않는 호출 요청입니다.")
        request.complete()
    }

    // --- Customer 전용 로직 ---

    fun getAvailableOptions(storeId: UUID): List<CustomerCallOptionResponse> {
        return callOptionRepository.findAllByStoreIdAndIsActiveTrue(storeId)
            .map { CustomerCallOptionResponse(it.id!!, it.name) }
    }

    @Transactional
    fun makeCall(tableId: UUID, request: CustomerCallCreateRequest) {
        val table = storeTableRepository.findByIdOrNull(tableId)
            ?: throw IllegalArgumentException("존재하지 않는 테이블입니다.")

        val option = callOptionRepository.findByIdOrNull(request.optionId)
            ?: throw IllegalArgumentException("존재하지 않는 호출 옵션입니다.")

        val callRequest = CallRequest(
            table = table,
            callOption = option,
            status = CallStatus.PENDING,

        )
        callRequestRepository.save(callRequest)

        // TODO: 여기서 WebSocket을 통해 홀 직원 앱으로 실시간 알림 전송
    }

    fun CallRequest.toHallResponse() = HallCallRequestResponse(
        requestId = this.id!!,
        tableNumber = this.table.tableNumber,
        optionName = this.callOption.name,
        status = this.status,
        createdAt = this.createdAt
    )
}