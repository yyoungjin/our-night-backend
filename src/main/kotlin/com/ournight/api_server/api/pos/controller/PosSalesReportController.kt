package com.ournight.api_server.api.pos.controller

import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/pos/{storeId}/time-slots/{timeSlotId}/reports/sales")
class PosSalesReportController {
}