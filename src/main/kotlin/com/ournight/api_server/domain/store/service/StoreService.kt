package com.ournight.api_server.domain.store.application

import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.model.StoreTimeSlot
import com.ournight.api_server.domain.store.model.StoreMenuCategory
import com.ournight.api_server.domain.store.repository.StoreMenuCategoryRepository
import com.ournight.api_server.domain.store.view.StoreBasicUpdateCommand
import com.ournight.api_server.domain.store.view.StoreDetailResult
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateCommand
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateResult
import com.ournight.api_server.domain.store.view.StoreOperatingUpdateCommand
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
	private val storeMenuCategoryRepository: StoreMenuCategoryRepository,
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
		storeMenuCategoryRepository.saveAll(
			listOf(
				StoreMenuCategory(name = "메인메뉴", sequence = 1, store = saved),
				StoreMenuCategory(name = "사이드메뉴", sequence = 2, store = saved),
				StoreMenuCategory(name = "음료/주류", sequence = 3, store = saved),
			)
		)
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
			entranceFee = store.entranceFee,
			timeLimit = store.timeLimit,
			notices = store.notices.toList(),
		)
	}

	@Transactional
	fun updateBasic(user: User, storeId: UUID, command: StoreBasicUpdateCommand): UUID {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		command.name?.let { store.name = it }
		command.description?.let { store.description = it }
		
		// 이미지 URL 리스트 업데이트: 기존과 비교하여 제거된 것은 DB 링크만 제거 (S3 파일은 유지)
		command.mainImageUrls?.let { newImageUrls ->
			// 기존 이미지 URL과 새 이미지 URL 비교
			val existingUrls = store.mainImageUrls.toSet()
			val newUrls = newImageUrls.toSet()
			
			// 제거된 이미지는 DB 링크만 제거 (S3 파일은 유지)
			// 추가된 이미지는 새로 추가 (이미 S3에 업로드된 URL을 받는 것으로 가정)
			store.mainImageUrls = newImageUrls.toMutableList()
		}
		
		command.venueId?.let { store.venue = venueService.getVenue(it) }

		// 운영일시 리스트 수정 (기존 데이터 삭제 후 새로 추가)
		command.timeSlots?.let { timeSlots ->
			require(timeSlots.isNotEmpty()) { "timeSlots must not be empty" }
			timeSlots.forEach { slot ->
				require(slot.endTime.isAfter(slot.startTime)) { 
					"endTime (${slot.endTime}) must be after startTime (${slot.startTime})" 
				}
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
		}

		return store.id ?: error("store id is null")
	}

	@Transactional
	fun updateOps(user: User, storeId: UUID, command: StoreOpsUpdateCommand): UUID {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		command.bankName?.let { store.bankName = it }
		command.accountNumber?.let { store.accountNumber = it }
		command.entranceFee?.let { store.entranceFee = it }
		command.timeLimit?.let { store.timeLimit = it }
		command.notice?.let { store.notices = it.toMutableList() }

		return store.id ?: error("store id is null")
	}

	@Transactional
	fun updateOperating(user: User, storeId: UUID, command: StoreOperatingUpdateCommand): UUID {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		command.venueId?.let { store.venue = venueService.getVenue(it) }
		command.notice?.let { store.notices = it.toMutableList() }
		command.bankName?.let { store.bankName = it }
		command.accountNumber?.let { store.accountNumber = it }
		command.entranceFee?.let { store.entranceFee = it }
		command.timeLimit?.let { store.timeLimit = it }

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

