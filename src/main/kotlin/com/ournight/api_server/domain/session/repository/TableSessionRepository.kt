package com.ournight.api_server.domain.session.repository

import com.ournight.api_server.domain.session.model.TableSession
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface TableSessionRepository : JpaRepository<TableSession, UUID> {

    @Query(
        """
        select ts
        from TableSession ts
        left join fetch ts.participants p
        left join fetch p.pass
        where ts.table.id = :tableId
        and ts.status = 'ACTIVE'
        """
    )
    fun findActiveSessionByTableId(tableId: UUID): TableSession?
}