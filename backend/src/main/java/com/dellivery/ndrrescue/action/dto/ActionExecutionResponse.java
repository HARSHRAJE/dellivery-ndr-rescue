package com.dellivery.ndrrescue.action.dto;

import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.enums.ActionType;
import java.time.LocalDateTime;

public record ActionExecutionResponse(
        Long id,
        Long conversationId,
        String awb,
        ActionType actionType,
        ActionStatus status,
        String idempotencyKey,
        String requestPayload,
        String responsePayload,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
