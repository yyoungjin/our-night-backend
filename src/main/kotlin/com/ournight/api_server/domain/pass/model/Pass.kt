package com.ournight.api_server.domain.pass.model

import com.ournight.api_server.domain.store.domain.Store
import com.ournight.api_server.domain.user.model.User
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "passes")
class Pass(

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "UUID")
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id", nullable = false)
    val store: Store,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: PassStatus = PassStatus.INACTIVE,

    @Column(name = "activated_at")
    var activatedAt: LocalDateTime? = null,

    @Column(name = "expired_at")
    var expiredAt: LocalDateTime? = null,

    @CreationTimestamp
    val createdAt: LocalDateTime? = null,

    @UpdateTimestamp
    var updatedAt: LocalDateTime? = null
) {

    fun expire(now: LocalDateTime = LocalDateTime.now()) {
        if (status == PassStatus.EXPIRED) return
        status = PassStatus.EXPIRED
        if (expiredAt == null || expiredAt!!.isAfter(now)) {
            expiredAt = now
        }
    }

    fun isExpired(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val exp = expiredAt ?: return false
        return now.isAfter(exp)
    }

    fun isOrderable(now: LocalDateTime = LocalDateTime.now()): Boolean {
        if (status != PassStatus.ACTIVATED) return false
        val exp = expiredAt ?: return false
        return !now.isAfter(exp)
    }

}