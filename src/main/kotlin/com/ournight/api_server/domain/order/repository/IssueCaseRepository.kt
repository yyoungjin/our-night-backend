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

    @Query("""
        select distinct ic
        from IssueCase ic
        left join fetch ic.actions a
        join Order o on o.id = ic.orderId
        join o.session s
        join s.table t
        join t.store st
        where ic.id = :issueId
          and st.id = :storeId
    """)
    fun findByIdAndStoreId(
        @Param("issueId") issueId: UUID,
        @Param("storeId") storeId: UUID,
    ): IssueCase?

    @Query("""
        select distinct ic
        from IssueCase ic
        left join fetch ic.actions a
        join Order o on o.id = ic.orderId
        join o.session s
        join s.table t
        join t.store st
        where st.id = :storeId
          and ic.status = :status
        order by ic.createdAt desc
    """)
    fun findAllByStoreIdAndStatus(
        @Param("storeId") storeId: UUID,
        @Param("status") status: IssueCaseStatus,
    ): List<IssueCase>

    @Query("""
        select distinct ic
        from IssueCase ic
        left join fetch ic.actions a
        join Order o on o.id = ic.orderId
        join o.session s
        join s.table t
        join t.store st
        where st.id = :storeId
          and ic.status <> :status
        order by ic.createdAt desc
    """)
    fun findAllByStoreIdAndStatusNot(
        @Param("storeId") storeId: UUID,
        @Param("status") status: IssueCaseStatus,
    ): List<IssueCase>
}