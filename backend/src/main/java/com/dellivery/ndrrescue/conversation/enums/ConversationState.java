package com.dellivery.ndrrescue.conversation.enums;

public enum ConversationState {
    INITIATED,
    AWAITING_CUSTOMER,
    COLLECTING_INFORMATION,
    AWAITING_CONFIRMATION,
    EXECUTING_ACTION,
    ACTION_UNKNOWN,
    RESOLVED,
    HUMAN_HANDOFF,
    OPTED_OUT,
    CLOSED
}
