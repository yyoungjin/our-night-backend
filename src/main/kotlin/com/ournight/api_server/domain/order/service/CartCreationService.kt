package com.ournight.api_server.domain.order.service

import com.ournight.api_server.domain.order.model.Cart
import com.ournight.api_server.domain.order.repository.CartRepository
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class CartCreationService(
    private val cartRepository: CartRepository
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun getOrCreateCart(tableId: UUID): Cart {
        return cartRepository.findByTableId(tableId)
            ?: try {
                cartRepository.save(Cart(tableId = tableId))
            } catch (e: DataIntegrityViolationException) {
                // 동시 생성 충돌 시 재조회
                cartRepository.findByTableId(tableId)
                    ?: throw IllegalStateException("Cart creation failed concurrently")
            }
    }
}