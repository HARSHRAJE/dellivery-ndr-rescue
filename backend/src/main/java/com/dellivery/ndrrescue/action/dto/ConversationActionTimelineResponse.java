package com.dellivery.ndrrescue.action.dto;

import java.util.List;

public record ConversationActionTimelineResponse(
        List<ConversationActionTimelineItem> actions
) {
}
