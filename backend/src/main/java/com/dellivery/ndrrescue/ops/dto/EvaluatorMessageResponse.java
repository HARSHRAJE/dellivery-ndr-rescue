package com.dellivery.ndrrescue.ops.dto;

import java.time.LocalDateTime;

public record EvaluatorMessageResponse(
        String sender,
        String text,
        LocalDateTime createdAt
) {
}
