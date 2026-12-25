package com.dellivery.ndrrescue.customerchat.dto;

import java.util.List;

public record CustomerChatResponse(
        String customerName,
        String shipmentAwb,
        String conversationStatus,
        String preferredLanguage,
        List<CustomerChatMessageResponse> messages
) {
}
