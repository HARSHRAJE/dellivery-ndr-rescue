package com.dellivery.ndrrescue.ai.dto;

import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;

public record ConversationDecision(
        String reply,
        CustomerIntent intent,
        ProposedAction proposedAction,
        boolean requiresConfirmation,
        boolean conversationComplete,
        String language,
        double confidence
) {
}
