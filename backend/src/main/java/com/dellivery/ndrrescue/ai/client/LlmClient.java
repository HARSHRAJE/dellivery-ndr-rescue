package com.dellivery.ndrrescue.ai.client;

import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;

public interface LlmClient {

    ConversationDecision generateDecision(
            ConversationContext context,
            String customerMessage
    );

    ConversationDecision generateDecision(
            ConversationContext context,
            String customerMessage,
            String correctionInstruction
    );
}
