package com.dellivery.ndrrescue.conversation.dto;

import jakarta.validation.constraints.NotBlank;

public record StartConversationRequest(
        @NotBlank String ndrId
) {
}
