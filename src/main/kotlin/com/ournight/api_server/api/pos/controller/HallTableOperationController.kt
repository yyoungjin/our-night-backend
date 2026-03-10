package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.api.pos.dto.TableClearResponse
import com.ournight.api_server.api.pos.dto.TableMergeRequest
import com.ournight.api_server.api.pos.dto.TableMergeResponse
import com.ournight.api_server.api.pos.dto.TableMoveRequest
import com.ournight.api_server.api.pos.dto.TableMoveResponse
import com.ournight.api_server.api.pos.mapper.HallTableOperationMapper
import com.ournight.api_server.domain.session.service.SessionService
import com.ournight.api_server.domain.store.application.StoreTableService
import com.ournight.api_server.domain.store.model.StoreTableStatus
import com.ournight.api_server.global.error.ErrorCode
import com.ournight.api_server.global.error.exception.BusinessException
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
    private val hallTableOperationMapper: HallTableOperationMapper,
) {

    @PostMapping("/{tableId}/clear")
    fun clearTable(
        @PathVariable storeId: UUID,
        @PathVariable tableId: UUID,
    ): TableClearResponse {
        val table = storeTableService.getTable(tableId)
        storeTableService.validateTableBelongsToStore(table, storeId)

        val view = sessionService.clearTable(table)
        return hallTableOperationMapper.toClearResponse(view)
    }

    @PostMapping("/{fromTableId}/move")
    fun moveTable(
        @PathVariable storeId: UUID,
        @PathVariable fromTableId: UUID,
        @RequestBody request: TableMoveRequest,
    ): TableMoveResponse {
        require(fromTableId != request.toTableId) { "같은 테이블로 이동할 수 없습니다." }

        val fromTable = storeTableService.getTable(fromTableId)
        val targetTable = storeTableService.getTable(request.toTableId)

        storeTableService.validateTableBelongsToStore(fromTable, storeId)
        storeTableService.validateTableBelongsToStore(targetTable, storeId)

        if (targetTable.status != StoreTableStatus.VACANT) {
            throw BusinessException(ErrorCode.TABLE_NOT_VACANT)
        }

        val session = sessionService.findActiveSession(fromTableId)
        sessionService.moveSession(session, targetTable)

        val view = storeTableService.moveTableState(
            fromTableId = fromTableId,
            toTableId = request.toTableId,
            session.id!!
        )

        return hallTableOperationMapper.toMoveResponse(view)
    }

    @PostMapping("/merge")
    fun mergeTables(
        @PathVariable storeId: UUID,
        @RequestBody request: TableMergeRequest,
    ): TableMergeResponse {
        require(request.sourceTableId != request.targetTableId) { "같은 테이블끼리는 합석할 수 없습니다." }

        val sourceTable = storeTableService.getTable(request.sourceTableId)
        val targetTable = storeTableService.getTable(request.targetTableId)

        storeTableService.validateTableBelongsToStore(sourceTable, storeId)
        storeTableService.validateTableBelongsToStore(targetTable, storeId)

        val sourceSession = sessionService.findActiveSession(request.sourceTableId)
        val targetSession = sessionService.findActiveSession(request.targetTableId)

        val view = sessionService.mergeSessions(
            sourceSession = sourceSession,
            targetSession = targetSession,
            targetTable = targetTable,
        )

        storeTableService.clearTable(request.sourceTableId)

        return hallTableOperationMapper.toMergeResponse(view)
    }
}