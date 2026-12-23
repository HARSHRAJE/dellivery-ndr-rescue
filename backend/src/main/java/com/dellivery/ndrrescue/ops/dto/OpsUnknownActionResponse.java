package com.dellivery.ndrrescue.ops.dto;

import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.enums.ActionType;
import java.time.LocalDateTime;

public record OpsUnknownActionResponse(
        Long actionId,
        Long conversationId,
        String awb,
        ActionType actionType,
        ActionStatus status,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
