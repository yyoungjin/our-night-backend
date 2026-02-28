package com.ournight.api_server.domain.store.application

import com.ournight.api_server.api.host.dto.StoreSlotUpdateCommand
import com.ournight.api_server.domain.store.dao.StoreRepository
import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.store.view.StoreBasicUpdateCommand
import com.ournight.api_server.domain.store.view.StoreDetailResult
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateCommand
import com.ournight.api_server.domain.store.view.StoreOnboardingCreateResult
import com.ournight.api_server.domain.store.view.StoreOpsUpdateCommand
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.venue.model.Venue
import com.ournight.api_server.domain.venue.service.VenueService
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StoreService(
	private val storeRepository: StoreRepository,
	private val venueService: VenueService,
) {

	@Transactional
	fun createOnboarding(
		user: User,
		command: StoreOnboardingCreateCommand
	): StoreOnboardingCreateResult {

		if (command.openSlots.isEmpty()) {
			throw IllegalArgumentException("openSlots must not be empty")
		}

		val groupId = UUID.randomUUID()
		val ids = mutableListOf<UUID>()

		command.openSlots.forEach { slot ->
			if (slot.closeTime.isBefore(slot.openTime)) {
				throw IllegalArgumentException("closeTime must be after openTime")
			}

			val saved = storeRepository.save(
				Store(
					name = command.name,
					description = command.description,
					type = command.type,
					host = user,
					openTime = slot.openTime,
					closeTime = slot.closeTime,
					groupId = groupId,
					mainImageUrls = command.mainImageUrls.toMutableList(),
				)
			)
			ids += saved.id ?: throw IllegalStateException("saved store id is null")
		}

		return StoreOnboardingCreateResult(groupId = groupId, storeIds = ids)
	}

	@Transactional(readOnly = true)
	fun getStoreDetail(user: User, storeId: UUID): StoreDetailResult {
		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		val groupId = store.groupId ?: store.id ?: throw BusinessException(ErrorCode.STORE_NO_GROUP)

		return StoreDetailResult(
			storeId = store.id!!,
			groupId = groupId,
			type = store.type,
			name = store.name,
			description = store.description,
			mainImageUrls = store.mainImageUrls.toList(),
			venueId = store.venue?.id,
			openTime = store.openTime,
			closeTime = store.closeTime,
			bankName = store.bankName,
			accountNumber = store.accountNumber,
			timeLimit = store.timeLimit,
		)
	}

	@Transactional
	fun updateBasic(
		user: User,
		storeId: UUID,
		applyToGroup: Boolean,
		command: StoreBasicUpdateCommand
	): List<UUID> {

		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		val targetStores =
			if (applyToGroup) {
				val gid = store.groupId ?: store.id!!
				storeRepository.findAllByGroupId(gid)
			} else {
				listOf(store)
			}

		targetStores.forEach {
			command.name?.let { v -> it.name = v }
			command.description?.let { v -> it.description = v }
			command.mainImageUrls?.let { v -> it.mainImageUrls = v.toMutableList() }
			command.venueId?.let { vid ->
				it.venue = venueService.getVenue(vid)
			}
		}

		return targetStores.map { it.id!! }
	}

	@Transactional
	fun updateOps(
		user: User,
		storeId: UUID,
		applyToGroup: Boolean,
		command: StoreOpsUpdateCommand
	): List<UUID> {

		val store = storeRepository.findById(storeId).orElseThrow {
			BusinessException(ErrorCode.STORE_NOT_FOUND)
		}

		val targetStores =
			if (applyToGroup) {
				val gid = store.groupId ?: store.id!!
				storeRepository.findAllByGroupId(gid)
			} else {
				listOf(store)
			}

		targetStores.forEach {
			command.bankName?.let { v -> it.bankName = v }
			command.accountNumber?.let { v -> it.accountNumber = v }
			command.timeLimit?.let { v -> it.timeLimit = v }
			command.notice?.let { v -> it.notices = v.toMutableList()}
		}

		return targetStores.map { it.id!! }
	}


	@Transactional
	fun deleteStore(id: UUID): Boolean {
		return if (storeRepository.existsById(id)) {
			storeRepository.deleteById(id)
			true
		} else {
			false
		}
	}

}

