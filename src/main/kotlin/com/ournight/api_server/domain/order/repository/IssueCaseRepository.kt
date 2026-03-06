package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.model.IssueCase
import com.ournight.api_server.domain.order.model.IssueCaseStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface IssueCaseRepository : JpaRepository<IssueCase, UUID> {

    @Query(
        """
        select ic from IssueCase ic
        where ic.orderId in :orderIds
        """
    )
    fun findAllByOrderIds(@Param("orderIds") orderIds: List<UUID>): List<IssueCase>

    @Query(
        """
        select ic from IssueCase ic
        where ic.orderItemId in :orderItemIds
        """
    )
    fun findAllByOrderItemIds(@Param("orderItemIds") orderItemIds: List<UUID>): List<IssueCase>

    @Query(
        """
        select ic from IssueCase ic
        where ic.status = :status and ic.orderId in :orderIds
        """
    )
    fun findAllByStatusAndOrderIds(
        @Param("status") status: IssueCaseStatus,
        @Param("orderIds") orderIds: List<UUID>
    ): List<IssueCase>
}