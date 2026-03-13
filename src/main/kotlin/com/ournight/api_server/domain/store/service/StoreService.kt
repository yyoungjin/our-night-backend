package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.view.StoreBasicUpdateCommand
import com.ournight.api_server.domain.store.view.StoreDetailResult
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateCommand
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateResult
import com.ournight.api_server.domain.store.view.StoreOpsUpdateCommand
import com.ournight.api_server.domain.store.view.StoreTimeSlotCommand
import com.ournight.api_server.domain.store.view.StoreTimeSlotResult
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.service.VenueService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import kotlin.collections.isNotEmpty

@Service
@Transactional(readOnly = true)
class StoreService(
	private val storeRepository: StoreRepository,
	private val venueService: VenueService,
) {

	@Transactional
	fun createOnboarding(user: User, command: StoreOnboardingCreateCommand): StoreOnboardingCreateResult {
		// 같은 유저가 같은 이름의 스토어를 이미 가지고 있는지 확인
		val existingStores = storeRepository.findByHost(user)
		val duplicateNameStore = existingStores.find { it.name == command.name }
		if (duplicateNameStore != null) {
			throw BusinessException(ErrorCode.DUPLICATE_STORE_NAME)
		}

		require(command.timeSlots.isNotEmpty()) { "timeSlots must not be empty" }
		command.timeSlots.forEach {
			require(!it.endTime.isBefore(it.startTime)) { "endTime must be after startTime" }
			}

		val store = Store(
					name = command.name,
					description = command.description,
					type = command.type,
					host = user,
			mainImageUrls = (command.mainImageUrls ?: emptyList()).toMutableList(),
				)

		command.timeSlots.forEach { slot ->
			store.timeSlots += StoreTimeSlot(
				store = store,
				startTime = slot.startTime,
				endTime = slot.endTime,
			)
		}

		val saved = storeRepository.save(store)
		return StoreOnboardingCreateResult(storeId = saved.id ?: error("saved store id is null"))
	}

	fun getStoreDetail(user: User, storeId: UUID): StoreDetailResult {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		return StoreDetailResult(
			storeId = store.id ?: throw BusinessException(ErrorCode.STORE_NOT_FOUND),
			type = store.type,
			name = store.name,
			description = store.description,
			mainImageUrls = store.mainImageUrls.toList(),
			venueId = store.venue?.id,
			timeSlots = store.timeSlots
				.sortedBy { it.startTime }
				.map {
					StoreTimeSlotResult(
						slotId = it.id ?: error("timeSlot id is null"),
						startTime = it.startTime,
						endTime = it.endTime,
					)
				},
			bankName = store.bankName,
			accountNumber = store.accountNumber,
			timeLimit = store.timeLimit,
		)
	}

	@Transactional
	fun updateBasic(user: User, storeId: UUID, command: StoreBasicUpdateCommand): UUID {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		command.name?.let { store.name = it }
		command.description?.let { store.description = it }
		command.mainImageUrls?.let { store.mainImageUrls = it.toMutableList() }
		command.venueId?.let { store.venue = venueService.getVenue(it) }

		return store.id ?: error("store id is null")
	}

	@Transactional
	fun updateOps(user: User, storeId: UUID, command: StoreOpsUpdateCommand): UUID {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		command.bankName?.let { store.bankName = it }
		command.accountNumber?.let { store.accountNumber = it }
		command.timeLimit?.let { store.timeLimit = it }
		command.notice?.let { store.notices = it.toMutableList() }

		return store.id ?: error("store id is null")
	}

	@Transactional
	fun replaceTimeSlots(user: User, storeId: UUID, timeSlots: List<StoreTimeSlotCommand>): UUID {
		require(timeSlots.isNotEmpty()) { "timeSlots must not be empty" }
		timeSlots.forEach {
			require(!it.endTime.isBefore(it.startTime)) { "endTime must be after startTime" }
		}

		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		// orphanRemoval = true 이므로 clear() 하면 기존 row 삭제됨
		store.timeSlots.clear()
		timeSlots.forEach { slot ->
			store.timeSlots += StoreTimeSlot(
				store = store,
				startTime = slot.startTime,
				endTime = slot.endTime,
			)
		}

		return store.id ?: error("store id is null")
	}

	fun getMyStores(user: User): List<Store> {
		return storeRepository.findByHost(user)
	}

	fun getActiveStores(): List<Store> {
		return storeRepository.findAll() // 활성화 여부와 관계없이 모든 스토어 반환
	}

	fun getStoreById(storeId: UUID): Store? {
		return storeRepository.findById(storeId).orElse(null)
	}

	@Transactional
	fun deleteStore(storeId: UUID): Boolean {
		return if (storeRepository.existsById(storeId)) {
			storeRepository.deleteById(storeId)
			true
		} else {
			false
		}
	}

	@Transactional
	fun assertHost(storeId: UUID, userId: UUID) {
		val store = storeRepository.findById(storeId)
			.orElseThrow { BusinessException(ErrorCode.STORE_NOT_FOUND, "존재하지 않는 store 입니다. storeId=$storeId")}

		val hostId = store.host.id
			?: throw BusinessException(ErrorCode.STORE_HOST_NOT_FOUND,"store.host.id 가 없습니다. storeId=$storeId")

		if (hostId != userId) {
			throw BusinessException(ErrorCode.INCORRECT_HOST_FORBIDDEN)
		}
	}
}

