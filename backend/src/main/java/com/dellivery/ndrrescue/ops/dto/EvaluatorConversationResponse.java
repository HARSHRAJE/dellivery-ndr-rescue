package com.dellivery.ndrrescue.ops.dto;

import java.util.List;

public record EvaluatorConversationResponse(
        String ndrId,
        String state,
        String language,
        boolean humanTakeover,
        List<EvaluatorMessageResponse> messages,
        List<EvaluatorActionResponse> actions
) {
}
