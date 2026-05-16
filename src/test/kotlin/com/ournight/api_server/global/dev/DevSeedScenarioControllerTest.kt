package com.ournight.api_server.global.dev

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

class DevSeedScenarioControllerTest {
    private lateinit var mockMvc: MockMvc
    private lateinit var scenarioService: DevScenarioSeedService

    @BeforeEach
    fun setUp() {
        scenarioService = Mockito.mock(DevScenarioSeedService::class.java)
        val controller = DevSeedScenarioController(scenarioService)
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build()
    }

    @Test
    fun `store-discovery 시나리오 트리거를 호출할 수 있다`() {
        Mockito.`when`(scenarioService.seedStoreDiscoveryScenario())
            .thenReturn(
                DevScenarioSeedSummary(
                    scenario = "store-discovery",
                    createdCount = 4,
                    reusedCount = 8,
                    details = mapOf("scenarioStoreCreated" to 2),
                    message = "store-discovery scenario seed completed",
                )
            )

        mockMvc.perform(post("/__dev/seeds/scenarios/store-discovery"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.scenario").value("store-discovery"))
            .andExpect(jsonPath("$.createdCount").value(4))
            .andExpect(jsonPath("$.reusedCount").value(8))
            .andExpect(jsonPath("$.message").value("store-discovery scenario seed completed"))
    }

    @Test
    fun `pos 시나리오 트리거를 호출할 수 있다`() {
        Mockito.`when`(scenarioService.seedPosScenario())
            .thenReturn(
                DevScenarioSeedSummary(
                    scenario = "pos",
                    createdCount = 1,
                    reusedCount = 10,
                    details = mapOf("posExecuted" to 1),
                    message = "seed completed",
                )
            )

        mockMvc.perform(post("/__dev/seeds/scenarios/pos"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.scenario").value("pos"))
            .andExpect(jsonPath("$.createdCount").value(1))
            .andExpect(jsonPath("$.reusedCount").value(10))
            .andExpect(jsonPath("$.message").value("seed completed"))
    }
}
