package com.dellivery.ndrrescue.conversation.dto;

import java.time.LocalDateTime;

public record ConversationMessageResponse(
        Long id,
        String sender,
        String text,
        LocalDateTime createdAt
) {
}
