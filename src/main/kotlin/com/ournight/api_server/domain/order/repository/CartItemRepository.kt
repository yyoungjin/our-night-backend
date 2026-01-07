package com.ournight.api_server.domain.order.repository

import com.ournight.api_server.domain.order.model.CartItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CartItemRepository : JpaRepository<CartItem, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO cart_items (id, cart_id, menu_id, quantity, user_id, created_at, updated_at)
        VALUES (:id, :cartId, :menuId, :quantity, :userId, NOW(), NOW())
        ON CONFLICT (cart_id, menu_id) 
        DO UPDATE SET 
            quantity = cart_items.quantity + :quantity,
            updated_at = NOW()
    """, nativeQuery = true)
    fun upsertItem(
        @Param("id") id: UUID, // ID를 애플리케이션에서 생성해서 전달
        @Param("cartId") cartId: UUID,
        @Param("menuId") menuId: UUID,
        @Param("quantity") quantity: Int,
        @Param("userId") userId: UUID
    )

    // [Update] 수량 변경 (덮어쓰기)
    @Modifying
    @Query(value = """
        UPDATE cart_items 
        SET quantity = :quantity, updated_at = NOW() 
        WHERE cart_id = :cartId AND menu_id = :menuId
    """, nativeQuery = true)
    fun updateQuantity(
        @Param("cartId") cartId: UUID,
        @Param("menuId") menuId: UUID,
        @Param("quantity") quantity: Int
    )

    // [Delete] 단건 삭제
    @Modifying
    @Query(value = "DELETE FROM cart_items WHERE cart_id = :cartId AND menu_id = :menuId", nativeQuery = true)
    fun deleteItem(@Param("cartId") cartId: UUID, @Param("menuId") menuId: UUID)

    // [Clear] 장바구니 비우기
    @Modifying
    @Query(value = "DELETE FROM cart_items WHERE cart_id = :cartId", nativeQuery = true)
    fun clearCart(@Param("cartId") cartId: UUID)
}