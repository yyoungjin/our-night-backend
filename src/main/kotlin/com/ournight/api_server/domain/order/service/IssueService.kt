package com.ournight.api_server.domain.order.service


import com.ournight.api_server.api.host.dto.HostIssueActionType
import com.ournight.api_server.api.host.dto.IssueActionRequest
import com.ournight.api_server.api.host.dto.IssueSummaryResponse
import com.ournight.api_server.api.host.dto.toSummaryResponse
import com.ournight.api_server.domain.order.model.IssueExecutedForStatEvent
import com.ournight.api_server.domain.order.model.IssueStatus
import com.ournight.api_server.domain.order.repository.IssueRepository
import com.ournight.api_server.domain.order.repository.OrderItemRepository
import com.ournight.api_server.domain.order.repository.OrderRepository
import com.ournight.api_server.domain.store.repository.StoreTimeSlotRepository
import com.ournight.api_server.domain.store.service.StoreTimeSlotService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@Service
@Transactional
class IssueService(
    private val issueRepository: IssueRepository,
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val eventPublisher: ApplicationEventPublisher,
    private val storeTimeSlotRepository: StoreTimeSlotRepository,
    private val storeTimeSlotService: StoreTimeSlotService,
) {
    @Transactional(readOnly = true)
    fun getActiveIssues(storeId: UUID, startDate: LocalDate): List<IssueSummaryResponse> {
        val slot = storeTimeSlotService.getSlotStartedOn(storeId, startDate)
        return issueRepository
            .findAllByStoreIdAndTimeSlotIdAndStatusOrderByOpenedAtDesc(
                storeId,
                slot.id!!,
                IssueStatus.OPEN
            )
            .map { it.toSummaryResponse() }
    }

    @Transactional(readOnly = true)
    fun getHistoryIssues(storeId: UUID, startDate: LocalDate): List<IssueSummaryResponse> {
        val slot = storeTimeSlotService.getSlotStartedOn(storeId, startDate)
        return issueRepository
            .findAllByStoreIdAndTimeSlotIdAndStatusInOrderByOpenedAtDesc(
                storeId,
                slot.id!!,
                listOf(IssueStatus.EXECUTED, IssueStatus.REJECTED)
            )
            .map { it.toSummaryResponse() }
    }

    fun act(storeId: UUID, issueId: UUID, request: IssueActionRequest): IssueSummaryResponse {
        val issue = issueRepository.findByIdAndStoreId(issueId, storeId)
            ?: throw BusinessException(ErrorCode.ISSUE_NOT_FOUND, "이슈를 찾을 수 없습니다.")

        val originalOrder = orderRepository.findById(issue.orderId).orElseThrow {
            BusinessException(ErrorCode.ORDER_NOT_FOUND)
        }

        val orderItem = issue.orderItemId?.let { orderItemId ->
            orderItemRepository.findById(orderItemId).orElse(null)
        }
        val originalSlot = storeTimeSlotRepository.findSlotAt(storeId, originalOrder.orderedAt)
            ?: throw BusinessException(ErrorCode.TIMESLOT_INVALID, "해당 주문의 영업 슬롯을 찾을 수 없습니다.")
        val quantum = calculateQuantum(originalSlot.startTime, originalOrder.orderedAt)

        when (request.actionType) {
            HostIssueActionType.EXECUTE -> {
                issue.execute()

                eventPublisher.publishEvent(
                    IssueExecutedForStatEvent(
                        storeId = issue.storeId,
                        timeSlotId = originalSlot.id!!,
                        timeQuantum = quantum,
                        issueId = issue.id!!,
                        orderId = issue.orderId,
                        orderItemId = issue.orderItemId,
                        menuId = orderItem?.menu?.id,
                        menuName = orderItem?.menu?.name,
                        refundAmount = issue.refundAmount(),
                        refundQuantity = issue.refundQuantity(),
                    )
                )
            }
            HostIssueActionType.REJECT -> issue.reject()
        }

        return issue.toSummaryResponse()
    }

    private fun calculateQuantum(start: LocalDateTime, target: LocalDateTime): Int {
        return (Duration.between(start, target).toMinutes() / 30).toInt().coerceAtLeast(0)
    }
}