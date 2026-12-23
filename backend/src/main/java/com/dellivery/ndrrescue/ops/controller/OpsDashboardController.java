package com.dellivery.ndrrescue.ops.controller;

import com.dellivery.ndrrescue.ops.dto.OpsDashboardMetricsResponse;
import com.dellivery.ndrrescue.ops.service.OpsDashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ops/dashboard")
public class OpsDashboardController {

    private final OpsDashboardService opsDashboardService;

    public OpsDashboardController(OpsDashboardService opsDashboardService) {
        this.opsDashboardService = opsDashboardService;
    }

    @GetMapping("/metrics")
    public OpsDashboardMetricsResponse getMetrics() {
        return opsDashboardService.getMetrics();
    }
}
