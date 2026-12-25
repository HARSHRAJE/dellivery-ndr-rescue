package com.dellivery.ndrrescue.ops.controller;

import com.dellivery.ndrrescue.ops.dto.OpsDashboardMetricsResponse;
import com.dellivery.ndrrescue.ops.dto.EvaluatorConversationResponse;
import com.dellivery.ndrrescue.ops.dto.EvaluatorNdrResponse;
import com.dellivery.ndrrescue.ops.dto.OpsPageResponse;
import com.dellivery.ndrrescue.ops.service.OpsDashboardService;
import com.dellivery.ndrrescue.ops.service.PublicEvaluatorService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/evaluator")
public class PublicEvaluatorController {

    private final OpsDashboardService dashboardService;
    private final PublicEvaluatorService evaluatorService;

    public PublicEvaluatorController(
            OpsDashboardService dashboardService,
            PublicEvaluatorService evaluatorService
    ) {
        this.dashboardService = dashboardService;
        this.evaluatorService = evaluatorService;
    }

    @GetMapping("/metrics")
    public OpsDashboardMetricsResponse getMetrics() {
        return dashboardService.getMetrics();
    }

    @GetMapping("/ndr")
    public OpsPageResponse<EvaluatorNdrResponse> listNdrs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return evaluatorService.listNdrs(page, size);
    }

    @GetMapping("/ndr/{ndrId}/conversation")
    public EvaluatorConversationResponse getConversation(
            @PathVariable String ndrId
    ) {
        return evaluatorService.getConversation(ndrId);
    }
}
