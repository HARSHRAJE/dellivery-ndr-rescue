package com.dellivery.ndrrescue.customerchat.dto;

import java.time.Instant;

public record CustomerChatLinkInfoResponse(
        String chatUrl,
        String linkStatus,
        String notificationStatus,
        Instant expiresAt
) {
}
