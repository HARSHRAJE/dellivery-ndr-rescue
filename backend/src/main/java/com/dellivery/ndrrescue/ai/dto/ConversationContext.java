package com.dellivery.ndrrescue.ai.dto;

import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import java.util.List;

public record ConversationContext(
        String ndrReason,
        String courierRemark,
        int attemptNo,
        String paymentMode,
        String preferredLanguage,
        String conversationState,
        ProposedAction pendingAction,
        String pendingActionDetails,
        List<ConversationHistoryMessage> history
) {

    public record ConversationHistoryMessage(
            String sender,
            String text
    ) {
    }
}
