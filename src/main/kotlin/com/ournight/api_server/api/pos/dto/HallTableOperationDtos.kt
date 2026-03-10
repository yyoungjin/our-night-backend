package com.ournight.api_server.api.pos.dto

import java.util.UUID

data class TableMoveRequest(val toTableId: UUID)
data class TableMergeRequest(val sourceTableId: UUID, val targetTableId: UUID)