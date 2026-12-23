package com.dellivery.ndrrescue.ops.dto;

import java.time.LocalDateTime;

public record OpsConversationSummaryResponse(
        Long conversationId,
        String awb,
        String customerName,
        String reason,
        String language,
        String state,
        boolean humanTakeover,
        String lastMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
