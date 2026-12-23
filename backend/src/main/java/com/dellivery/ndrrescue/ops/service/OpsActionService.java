package com.dellivery.ndrrescue.ops.service;

import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.action.service.ActionExecutionNotFoundException;
import com.dellivery.ndrrescue.action.service.ActionExecutionService;
import com.dellivery.ndrrescue.action.service.ActionReconciliationService;
import com.dellivery.ndrrescue.ops.dto.OpsUnknownActionResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OpsActionService {

    private final ActionExecutionRepository actionExecutionRepository;
    private final ActionExecutionService actionExecutionService;
    private final ActionReconciliationService actionReconciliationService;

    public OpsActionService(
            ActionExecutionRepository actionExecutionRepository,
            ActionExecutionService actionExecutionService,
            ActionReconciliationService actionReconciliationService
    ) {
        this.actionExecutionRepository = actionExecutionRepository;
        this.actionExecutionService = actionExecutionService;
        this.actionReconciliationService = actionReconciliationService;
    }

    @Transactional(readOnly = true)
    public List<OpsUnknownActionResponse> getUnknownActions() {
        return actionExecutionRepository
                .findByStatusOrderByCreatedAtAsc(ActionStatus.UNKNOWN)
                .stream()
                .map(action -> new OpsUnknownActionResponse(
                        action.getId(),
                        action.getConversation().getId(),
                        action.getAwb(),
                        action.getActionType(),
                        action.getStatus(),
                        action.getErrorMessage(),
                        action.getCreatedAt(),
                        action.getUpdatedAt()
                ))
                .toList();
    }

    public OpsUnknownActionResponse reconcile(Long actionId) {
        var action = actionExecutionRepository.findById(actionId)
                .orElseThrow(() -> new ActionExecutionNotFoundException(actionId));
        if (action.getStatus() != ActionStatus.UNKNOWN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only UNKNOWN actions can be reconciled"
            );
        }

        actionReconciliationService.reconcileUnknownAction(actionId);
        var reconciled = actionExecutionService.getActionExecution(actionId);
        return new OpsUnknownActionResponse(
                reconciled.id(),
                reconciled.conversationId(),
                reconciled.awb(),
                reconciled.actionType(),
                reconciled.status(),
                reconciled.errorMessage(),
                reconciled.createdAt(),
                reconciled.updatedAt()
        );
    }
}
