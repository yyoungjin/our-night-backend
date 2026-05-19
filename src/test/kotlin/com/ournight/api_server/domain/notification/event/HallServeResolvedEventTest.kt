package com.ournight.api_server.domain.notification.event

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

class HallServeResolvedEventTest {

    @Test
    fun `hall serve resolved event carries the current order status`() {
        val event = HallServeResolvedEvent(
            storeId = UUID.randomUUID(),
            orderId = UUID.randomUUID(),
            orderItemId = UUID.randomUUID(),
            sessionId = UUID.randomUUID(),
            tableId = UUID.randomUUID(),
            tableNumber = 3,
            menuId = UUID.randomUUID(),
            menuName = "김치전",
            currentQty = 1,
            requiresCooking = false,
            currentOrderStatus = "COMPLETED",
        )

        assertThat(event.currentItemStatus).isEqualTo("SERVED")
        assertThat(event.currentOrderStatus).isEqualTo("COMPLETED")
        assertThat(event.eventStatus).isEqualTo("RESOLVED")
    }
}
