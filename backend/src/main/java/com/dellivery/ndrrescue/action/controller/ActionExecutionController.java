package com.dellivery.ndrrescue.action.controller;

import com.dellivery.ndrrescue.action.dto.ActionExecutionResponse;
import com.dellivery.ndrrescue.action.dto.ActionReconciliationRequest;
import com.dellivery.ndrrescue.action.service.ActionExecutionService;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/actions")
public class ActionExecutionController {

    private final ActionExecutionService actionExecutionService;

    public ActionExecutionController(ActionExecutionService actionExecutionService) {
        this.actionExecutionService = actionExecutionService;
    }

    @GetMapping("/{id}")
    public ActionExecutionResponse getActionExecution(@PathVariable Long id) {
        return actionExecutionService.getActionExecution(id);
    }

    @GetMapping("/conversation/{conversationId}")
    public List<ActionExecutionResponse> getConversationExecutions(
            @PathVariable Long conversationId
    ) {
        return actionExecutionService.getConversationExecutions(conversationId);
    }

    @PostMapping("/{id}/reconcile")
    public ActionExecutionResponse reconcileUnknownAction(
            @PathVariable Long id,
            @Valid @RequestBody ActionReconciliationRequest request
    ) {
        return actionExecutionService.reconcileUnknownAction(id, request.outcome());
    }
}
