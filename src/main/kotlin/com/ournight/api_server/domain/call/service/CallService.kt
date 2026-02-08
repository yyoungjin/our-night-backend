package com.ournight.api_server.domain.call.service

import com.ournight.api_server.api.customer.dto.CustomerCallCreateRequest
import com.ournight.api_server.api.customer.dto.CustomerCallOptionResponse
import com.ournight.api_server.api.host.dto.HostCallOptionUpsertRequest
import com.ournight.api_server.api.host.dto.HallCallRequestResponse
import com.ournight.api_server.domain.call.model.CallOption
import com.ournight.api_server.domain.call.model.CallRequest
import com.ournight.api_server.domain.call.model.CallStatus
import com.ournight.api_server.domain.call.repository.CallOptionRepository
import com.ournight.api_server.domain.call.repository.CallRequestRepository
import com.ournight.api_server.domain.notification.event.CustomerCallEvent
import com.ournight.api_server.domain.notification.event.CustomerCallResolvedEvent
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CallService(
    private val callOptionRepository: CallOptionRepository,
    private val callRequestRepository: CallRequestRepository,
    private val storeTableRepository: StoreTableRepository,
    private val storeRepository: StoreRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    // --- Host 전용 로직 ---
    @Transactional
    fun createCallOption(storeId: UUID, request: HostCallOptionUpsertRequest) {
        val store = storeRepository.findByIdOrNull(storeId)
            ?: throw BusinessException(ErrorCode.STORE_NOT_FOUND)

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
    fun updateCallOption(storeId: UUID, optionId: UUID, request: HostCallOptionUpsertRequest) {
        val option = callOptionRepository.findByIdOrNull(optionId)
            ?: throw BusinessException(ErrorCode.CALL_OPTION_NOT_FOUND)

        if (option.store.id != storeId) {
            throw BusinessException(ErrorCode.UNAUTHORIZED_STORE)
        }

        option.update(request.name, request.isActive)
    }

    @Transactional
    fun deleteCallOption(storeId: UUID, optionId: UUID) {
        val option = callOptionRepository.findByIdOrNull(optionId)
            ?: throw BusinessException(ErrorCode.CALL_OPTION_NOT_FOUND)

        if (option.store.id != storeId) {
            throw BusinessException(ErrorCode.UNAUTHORIZED_STORE)
        }

        callOptionRepository.delete(option)
    }


    // ---- POS 전용 로직 -----
    @Transactional
    fun acceptCall(callRequestId: UUID) {
        val request = callRequestRepository.findByIdOrNull(callRequestId)
            ?: throw BusinessException(ErrorCode.CALL_REQUEST_NOT_FOUND)

        if (request.status == CallStatus.IN_PROGRESS) return
        if (request.status == CallStatus.COMPLETED) return

        request.accept()
    }

    @Transactional
    fun completeCall(requestId: UUID) {
        val request = callRequestRepository.findByIdOrNull(requestId)
            ?: throw BusinessException(ErrorCode.CALL_REQUEST_NOT_FOUND)

        if (request.status == CallStatus.COMPLETED) return

        request.complete()

        eventPublisher.publishEvent(
            CustomerCallResolvedEvent(
                storeId = request.table.store.id!!,
                requestId = request.id!!,
                tableNumber = request.table.tableNumber.toString()
            )
        )
    }

    // --- Customer 전용 로직 ---

    fun getAvailableOptions(storeId: UUID): List<CustomerCallOptionResponse> {
        return callOptionRepository.findAllByStoreIdAndIsActiveTrue(storeId)
            .map { CustomerCallOptionResponse(it.id!!, it.name) }
    }

    @Transactional
    fun makeCall(request: CustomerCallCreateRequest) {
        val table = storeTableRepository.findByIdOrNull(request.tableId)
            ?: throw BusinessException(ErrorCode.TABLE_NOT_FOUND)

        val option = callOptionRepository.findByIdOrNull(request.optionId)
            ?: throw BusinessException(ErrorCode.CALL_OPTION_NOT_FOUND)

        val callRequest = CallRequest(
            table = table,
            callOption = option,
            status = CallStatus.PENDING,
        )
        val savedRequest = callRequestRepository.save(callRequest)

        eventPublisher.publishEvent(
            CustomerCallEvent(
                storeId = table.store.id!!,
                requestId = savedRequest.id!!,
                tableNumber = table.tableNumber,
                optionName = option.name,
                callStatus = savedRequest.status,
                createdAt = savedRequest.createdAt
                // status = "OPEN"은 default 사용
            )
        )
    }

    private fun CallRequest.toHallResponse() = HallCallRequestResponse(
        id = this.id!!,
        tableNumber = this.table.tableNumber,
        optionName = this.callOption.name,
        status = this.status,
        createdAt = this.createdAt
    )


}