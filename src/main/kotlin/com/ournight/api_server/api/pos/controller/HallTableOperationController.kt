package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.pos.dto.TableMergeRequest
import com.ournight.api_server.api.pos.dto.TableMoveRequest
import com.ournight.api_server.domain.session.service.SessionService
import com.ournight.api_server.domain.store.application.StoreTableService
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/pos/{storeId}/hall/table-operations")
class HallTableOperationController(
    private val sessionService: SessionService,
    private val storeTableService: StoreTableService,
) {

    @PostMapping("/{tableId}/clear")
    fun clearTable(
        @PathVariable storeId: UUID,
        @PathVariable tableId: UUID,
    ) {

        val activeSession = sessionService.findActiveSessionOrNull(tableId)

        if (activeSession != null) {
            throw IllegalStateException("active session이 존재합니다")
        }

        storeTableService.clearTable(tableId)
    }

    @PostMapping("/{fromTableId}/move")
    fun moveTable(
        @PathVariable storeId: UUID,
        @PathVariable fromTableId: UUID,
        @RequestBody request: TableMoveRequest
    ) {

        val session = sessionService.findActiveSession(fromTableId)

        val targetTable = storeTableService.getTable(request.toTableId)

        sessionService.moveSession(session, targetTable)

        storeTableService.moveTableState(fromTableId, request.toTableId)
    }

    @PostMapping("/merge")
    fun mergeTables(
        @PathVariable storeId: UUID,
        @RequestBody request: TableMergeRequest
    ) {

        val sourceSession = sessionService.findActiveSession(request.sourceTableId)
        val targetSession = sessionService.findActiveSession(request.targetTableId)

        val targetTable = storeTableService.getTable(request.targetTableId)

        sessionService.mergeSessions(
            sourceSession,
            targetSession,
            targetTable
        )

        storeTableService.clearTable(request.sourceTableId)
    }
}