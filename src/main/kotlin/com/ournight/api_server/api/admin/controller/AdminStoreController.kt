package com.ournight.api_server.api.admin.controller

import com.ournight.api_server.domain.store.application.StoreService
import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.LoginUser
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/admin/stores")
class AdminStoreController(
    private val storeService: StoreService,
) {
    @DeleteMapping("/{storeId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Suppress("UNUSED_PARAMETER")
    fun deleteStore(
        @LoginUser user: User,
        @PathVariable storeId: UUID,
    ): ResponseEntity<Void> {
        storeService.hardDeleteStore(storeId)
        return ResponseEntity.noContent().build()
    }
}
