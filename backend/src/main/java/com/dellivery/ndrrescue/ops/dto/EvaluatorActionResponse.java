package com.dellivery.ndrrescue.ops.dto;

import java.time.LocalDateTime;

public record EvaluatorActionResponse(
        String actionType,
        String status,
        LocalDateTime createdAt
) {
}
