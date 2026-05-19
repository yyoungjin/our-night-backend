package com.ournight.api_server.global.dev

import org.junit.jupiter.api.Test
import org.mockito.Mockito

class PosDevSeedRunnerConfigTest {

    @Test
    fun `enabled true이면 base seed를 실행한다`() {
        val config = PosDevSeedRunnerConfig()
        val baseDevSeedService = Mockito.mock(BaseDevSeedService::class.java)
        Mockito.`when`(baseDevSeedService.seed())
            .thenReturn(BaseDevSeedSummary(createdCount = 3, reusedCount = 1, details = emptyMap()))

        val runner = config.posDevSeedRunner(baseDevSeedService, true)
        runner.run()

        Mockito.verify(baseDevSeedService).seed()
    }

    @Test
    fun `enabled false이면 base seed를 실행하지 않는다`() {
        val config = PosDevSeedRunnerConfig()
        val baseDevSeedService = Mockito.mock(BaseDevSeedService::class.java)

        val runner = config.posDevSeedRunner(baseDevSeedService, false)
        runner.run()

        Mockito.verify(baseDevSeedService, Mockito.never()).seed()
    }
}
