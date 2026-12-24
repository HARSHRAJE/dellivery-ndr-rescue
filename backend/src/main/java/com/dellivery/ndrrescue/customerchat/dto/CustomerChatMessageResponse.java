package com.dellivery.ndrrescue.customerchat.dto;

import java.time.LocalDateTime;

public record CustomerChatMessageResponse(
        String sender,
        String message,
        LocalDateTime createdAt
) {
}
