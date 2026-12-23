package com.dellivery.ndrrescue.ops.dto;

import java.math.BigDecimal;

public record OpsDashboardMetricsResponse(
        long totalNdrs,
        long openNdrs,
        long totalConversations,
        long rescuedShipments,
        long rtoCount,
        long pendingConversations,
        long humanTakeovers,
        BigDecimal rescueRate
) {
}
