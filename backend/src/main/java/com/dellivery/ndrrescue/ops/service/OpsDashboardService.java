package com.dellivery.ndrrescue.ops.service;

import com.dellivery.ndrrescue.ops.dto.OpsDashboardMetricsResponse;
import com.dellivery.ndrrescue.ops.repository.OpsReadRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OpsDashboardService {

    private final OpsReadRepository opsReadRepository;

    public OpsDashboardService(OpsReadRepository opsReadRepository) {
        this.opsReadRepository = opsReadRepository;
    }

    @Transactional(readOnly = true)
    public OpsDashboardMetricsResponse getMetrics() {
        var metrics = opsReadRepository.getDashboardAggregate();
        BigDecimal rescueRate = metrics.getEligibleNdrShipments() == 0
                ? BigDecimal.ZERO.setScale(2)
                : BigDecimal.valueOf(metrics.getRescuedShipments())
                        .multiply(BigDecimal.valueOf(100))
                        .divide(
                                BigDecimal.valueOf(metrics.getEligibleNdrShipments()),
                                2,
                                RoundingMode.HALF_UP
                        );
        return new OpsDashboardMetricsResponse(
                metrics.getTotalNdrs(),
                metrics.getOpenNdrs(),
                metrics.getTotalConversations(),
                metrics.getRescuedShipments(),
                metrics.getRtoCount(),
                metrics.getPendingConversations(),
                metrics.getHumanTakeovers(),
                rescueRate
        );
    }
}
