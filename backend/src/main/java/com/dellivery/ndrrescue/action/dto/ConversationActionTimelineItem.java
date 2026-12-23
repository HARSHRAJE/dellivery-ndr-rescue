package com.dellivery.ndrrescue.action.dto;

import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.enums.ActionType;
import java.time.LocalDateTime;

public record ConversationActionTimelineItem(
        ActionType actionType,
        ActionStatus status,
        LocalDateTime createdAt
) {
}
