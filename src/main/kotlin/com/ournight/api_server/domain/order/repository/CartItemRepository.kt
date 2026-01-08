package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.model.CartItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CartItemRepository : JpaRepository<CartItem, UUID> {

    @Query(value = """
        INSERT INTO cart_items (id, cart_id, menu_id, quantity, user_id, created_at, updated_at)
        VALUES (:id, :cartId, :menuId, :quantity, :userId, NOW(), NOW())
        ON CONFLICT (cart_id, menu_id) 
        DO UPDATE SET 
            quantity = cart_items.quantity + :quantity,
            updated_at = NOW()
        RETURNING quantity
    """, nativeQuery = true)
    fun upsertItem(
        @Param("id") id: UUID,
        @Param("cartId") cartId: UUID,
        @Param("menuId") menuId: UUID,
        @Param("quantity") quantity: Int,
        @Param("userId") userId: UUID
    ): Int

    // [Update] 수량 변경 (덮어쓰기)
    @Query(value = """
        UPDATE cart_items 
        SET quantity = :quantity, updated_at = NOW()
        WHERE cart_id = :cartId AND menu_id = :menuId
        RETURNING quantity
    """, nativeQuery = true)
    fun updateQuantity(
        @Param("cartId") cartId: UUID,
        @Param("menuId") menuId: UUID,
        @Param("quantity") quantity: Int
    ): Int? // 없으면 null 반환

    // 단건 삭제
    @Modifying
    @Query(value = "DELETE FROM cart_items WHERE cart_id = :cartId AND menu_id = :menuId", nativeQuery = true)
    fun deleteItem(@Param("cartId") cartId: UUID, @Param("menuId") menuId: UUID)

    // 전체 삭제 (장바구니 비우기)
    @Modifying
    @Query(value = "DELETE FROM cart_items WHERE cart_id = :cartId", nativeQuery = true)
    fun clearCart(@Param("cartId") cartId: UUID)
}