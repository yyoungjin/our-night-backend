package com.ournight.api_server.domain.order.model

import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import org.hibernate.annotations.Type
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "carts", indexes = [Index(columnList = "table_id", unique = true)])
class Cart(
    @Id
    @Column(columnDefinition = "uuid")
    val id: UUID = UUID.randomUUID(),

    // 어떤 테이블의 장바구니인가?
    @Column(nullable = false, unique = true)
    val tableId: UUID,

    // 장바구니 아이템들
    @OneToMany(mappedBy = "cart", cascade = [CascadeType.ALL], orphanRemoval = true)
    val items: MutableList<CartItem> = mutableListOf()


) {
    fun addItem(item: CartItem) {
        this.items.add(item)
        item.cart = this
    }

    fun removeItem(item: CartItem) {
        this.items.remove(item)
        item.cart = null
    }
}