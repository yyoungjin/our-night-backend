package com.ournight.api_server.domain.pass.repository

import com.ournight.api_server.domain.pass.model.Pass
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface PassRepository : JpaRepository<Pass, UUID> {
    fun findByUserIdAndTimeSlotId(userId: UUID, slotId: UUID): Pass?

    fun existsByTimeSlot_Id(timeSlotId: UUID): Boolean

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        delete from Pass p
        where p.id in (
            select p2.id
            from Pass p2
            where p2.timeSlot.store.id = :storeId
        )
        """
    )
    fun deleteAllByStoreId(@Param("storeId") storeId: UUID): Int
}
