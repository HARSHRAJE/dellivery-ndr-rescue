package com.dellivery.ndrrescue.conversation.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationResponse(
        Long id,
        String ndrId,
        String awb,
        String state,
        String language,
        List<ConversationMessageResponse> messages,
        LocalDateTime createdAt
) {
}
