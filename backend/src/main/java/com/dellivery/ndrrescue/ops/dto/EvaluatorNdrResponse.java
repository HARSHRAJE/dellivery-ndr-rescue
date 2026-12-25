package com.dellivery.ndrrescue.ops.dto;

public record EvaluatorNdrResponse(
        String ndrId,
        String customerNameMasked,
        String phoneNumberMasked,
        String reason,
        Integer attemptNo,
        String status,
        String conversationState
) {
}
