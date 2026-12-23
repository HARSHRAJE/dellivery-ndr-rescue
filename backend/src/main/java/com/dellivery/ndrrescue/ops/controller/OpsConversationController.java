package com.dellivery.ndrrescue.ops.controller;

import com.dellivery.ndrrescue.conversation.dto.SendMessageRequest;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.ops.dto.OpsConversationDetailResponse;
import com.dellivery.ndrrescue.ops.dto.OpsConversationSummaryResponse;
import com.dellivery.ndrrescue.ops.dto.OpsPageResponse;
import com.dellivery.ndrrescue.ops.service.OpsConversationService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ops/conversations")
public class OpsConversationController {

    private final OpsConversationService opsConversationService;

    public OpsConversationController(OpsConversationService opsConversationService) {
        this.opsConversationService = opsConversationService;
    }

    @GetMapping
    public OpsPageResponse<OpsConversationSummaryResponse> list(
            @RequestParam(required = false) ConversationState state,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Boolean humanTakeover,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) String awb,
            @RequestParam(required = false) LocalDate createdFrom,
            @RequestParam(required = false) LocalDate createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return opsConversationService.list(
                state,
                language,
                humanTakeover,
                reason,
                awb,
                createdFrom,
                createdTo,
                page,
                size
        );
    }

    @GetMapping("/{conversationId}")
    public OpsConversationDetailResponse getDetail(
            @PathVariable Long conversationId
    ) {
        return opsConversationService.getDetail(conversationId);
    }

    @PostMapping("/{id}/takeover")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void takeOver(@PathVariable Long id) {
        opsConversationService.takeOver(id);
    }

    @PostMapping("/{id}/resume")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resume(@PathVariable Long id) {
        opsConversationService.resume(id);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reply(
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request
    ) {
        opsConversationService.reply(id, request.text());
    }
}
