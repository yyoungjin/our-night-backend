package com.ournight.api_server.domain.notification

import java.util.UUID

enum class PosRole {
    HALL,
    KITCHEN,
    DOOR;

    fun toStreamSuffix(): String = when (this) {
        HALL -> "hall"
        KITCHEN -> "kitchen"
        DOOR -> "door"
    }

    companion object {
        fun streamKey(storeId: UUID, role: PosRole): String =
            "notification:store:$storeId:${role.toStreamSuffix()}"

        fun streamKey(storeId: String, role: PosRole): String =
            "notification:store:$storeId:${role.toStreamSuffix()}"
    }
}

