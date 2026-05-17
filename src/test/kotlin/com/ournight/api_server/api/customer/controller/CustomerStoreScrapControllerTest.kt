package com.ournight.api_server.api.customer.controller

import com.ournight.api_server.api.customer.dto.CustomerStoreByDateResponse
import com.ournight.api_server.domain.store.application.StoreScrapService
import com.ournight.api_server.domain.user.model.User
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import java.util.UUID

class CustomerStoreScrapControllerTest {
    private lateinit var storeScrapService: StoreScrapService
    private lateinit var controller: CustomerStoreScrapController

    @BeforeEach
    fun setUp() {
        storeScrapService = Mockito.mock(StoreScrapService::class.java)
        controller = CustomerStoreScrapController(storeScrapService)
    }

    @Test
    fun `스크랩 API는 204를 반환한다`() {
        val userId = UUID.randomUUID()
        val storeId = UUID.randomUUID()
        val user = User(id = userId, kakaoId = 10L, nickname = "tester")

        val response = controller.scrapStore(user, storeId)

        assertThat(response.statusCode.value()).isEqualTo(204)
        Mockito.verify(storeScrapService).scrapStore(userId, storeId)
    }

    @Test
    fun `스크랩 취소 API는 204를 반환한다`() {
        val userId = UUID.randomUUID()
        val storeId = UUID.randomUUID()
        val user = User(id = userId, kakaoId = 10L, nickname = "tester")

        val response = controller.unscrapStore(user, storeId)

        assertThat(response.statusCode.value()).isEqualTo(204)
        Mockito.verify(storeScrapService).unscrapStore(userId, storeId)
    }

    @Test
    fun `내 스크랩 목록 API는 service 결과를 그대로 반환한다`() {
        val userId = UUID.randomUUID()
        val user = User(id = userId, kakaoId = 10L, nickname = "tester")
        val expected = emptyList<CustomerStoreByDateResponse>()

        Mockito.`when`(storeScrapService.getMyScrappedStores(userId))
            .thenReturn(expected)

        val response = controller.getScrappedStores(user)

        assertThat(response.statusCode.value()).isEqualTo(200)
        assertThat(response.body).isEqualTo(expected)
    }
}
