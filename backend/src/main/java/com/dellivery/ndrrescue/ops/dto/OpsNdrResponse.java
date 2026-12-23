package com.dellivery.ndrrescue.ops.dto;

public record OpsNdrResponse(
        String ndrId,
        String awb,
        String customerName,
        String reason,
        String paymentMode,
        String status,
        String city,
        String conversationState,
        Long conversationId
) {
}
