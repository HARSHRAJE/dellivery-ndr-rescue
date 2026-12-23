package com.dellivery.ndrrescue.ops.dto;

import com.dellivery.ndrrescue.action.dto.ConversationActionTimelineItem;
import com.dellivery.ndrrescue.conversation.dto.ConversationMessageResponse;
import java.util.List;

public record OpsConversationDetailResponse(
        Long conversationId,
        String ndrId,
        String awb,
        String state,
        String language,
        boolean humanTakeover,
        List<ConversationMessageResponse> messages,
        List<ConversationActionTimelineItem> actions
) {
}
