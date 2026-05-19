package com.ournight.api_server.api.pos.controller

import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.global.annotation.CheckStoreOwner
import com.ournight.api_server.global.annotation.LoginUser
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping

class PosOwnerProtectionContractTest {

    @Test
    fun `POS order history endpoints require owner check and login user`() {
        val methods = PosOrderHistoryController::class.java.declaredMethods
            .filter { it.isAnnotationPresent(GetMapping::class.java) }

        assertThat(methods).extracting<String> { it.name }
            .containsExactlyInAnyOrder(
                "listActiveOrders",
                "getActiveOrderByTable",
                "listOrderHistory",
                "getOrderHistoryBySession",
            )

        methods.forEach { method ->
            assertThat(method.isAnnotationPresent(CheckStoreOwner::class.java))
                .describedAs("${method.name} must require store-owner authorization")
                .isTrue()
            assertThat(method.hasLoginUserParameter())
                .describedAs("${method.name} must receive the logged-in user")
                .isTrue()
        }
    }

    @Test
    fun `POS refund endpoints require owner check and login user`() {
        val methods = PosRefundController::class.java.declaredMethods
            .filter {
                it.isAnnotationPresent(GetMapping::class.java) ||
                    it.isAnnotationPresent(PostMapping::class.java)
            }

        assertThat(methods).extracting<String> { it.name }
            .containsExactlyInAnyOrder(
                "getActiveIssues",
                "getHistoricalIssues",
                "createServedItemRefund",
            )

        methods.forEach { method ->
            assertThat(method.isAnnotationPresent(CheckStoreOwner::class.java))
                .describedAs("${method.name} must require store-owner authorization")
                .isTrue()
            assertThat(method.hasLoginUserParameter())
                .describedAs("${method.name} must receive the logged-in user")
                .isTrue()
        }
    }

    private fun java.lang.reflect.Method.hasLoginUserParameter(): Boolean =
        parameters.any { parameter ->
            parameter.type == User::class.java &&
                parameter.annotations.any { it.annotationClass.java == LoginUser::class.java }
        }
}
