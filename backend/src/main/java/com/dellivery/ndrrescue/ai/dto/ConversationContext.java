package com.dellivery.ndrrescue.ai.dto;

import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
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
        List<ConversationHistoryMessage> history,
        ServiceabilityResponse serviceability
) {

    public ConversationContext(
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
        this(
                ndrReason,
                courierRemark,
                attemptNo,
                paymentMode,
                preferredLanguage,
                conversationState,
                pendingAction,
                pendingActionDetails,
                history,
                null
        );
    }

    public record ConversationHistoryMessage(
            String sender,
            String text
    ) {
    }
}
