package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.dto.ActionExecutionResponse;
import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.ConversationActionTimelineItem;
import com.dellivery.ndrrescue.action.dto.ConversationActionTimelineResponse;
import com.dellivery.ndrrescue.action.dto.PaymentSwitchRequest;
import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.action.dto.RtoRequest;
import com.dellivery.ndrrescue.action.entity.ActionExecutionEntity;
import com.dellivery.ndrrescue.action.enums.ActionReconciliationOutcome;
import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.enums.ActionType;
import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.ai.service.ConversationPiiRedactor;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConfirmationService;
import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import com.dellivery.ndrrescue.serviceability.service.ServiceabilityMessages;
import com.dellivery.ndrrescue.serviceability.service.ServiceabilityService;
import com.dellivery.ndrrescue.tms.client.TmsRequestTimeoutException;
import java.util.Comparator;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ActionExecutionService {

    private final ActionExecutionRepository actionExecutionRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ReattemptActionService reattemptActionService;
    private final AddressCorrectionActionService addressCorrectionActionService;
    private final PaymentSwitchActionService paymentSwitchActionService;
    private final RtoActionService rtoActionService;
    private final ActionReconciliationService actionReconciliationService;
    private final ObjectMapper objectMapper;
    private final ConversationPiiRedactor piiRedactor;
    private final ConfirmationService confirmationService;
    private final ServiceabilityService serviceabilityService;
    private final TransactionTemplate transactionTemplate;

    public ActionExecutionService(
            ActionExecutionRepository actionExecutionRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ReattemptActionService reattemptActionService,
            AddressCorrectionActionService addressCorrectionActionService,
            PaymentSwitchActionService paymentSwitchActionService,
            RtoActionService rtoActionService,
            ActionReconciliationService actionReconciliationService,
            ObjectMapper objectMapper,
            ConversationPiiRedactor piiRedactor,
            ConfirmationService confirmationService,
            ServiceabilityService serviceabilityService,
            PlatformTransactionManager transactionManager
    ) {
        this.actionExecutionRepository = actionExecutionRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.reattemptActionService = reattemptActionService;
        this.addressCorrectionActionService = addressCorrectionActionService;
        this.paymentSwitchActionService = paymentSwitchActionService;
        this.rtoActionService = rtoActionService;
        this.actionReconciliationService = actionReconciliationService;
        this.objectMapper = objectMapper;
        this.piiRedactor = piiRedactor;
        this.confirmationService = confirmationService;
        this.serviceabilityService = serviceabilityService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    public void executeConfirmedAction(
            Long conversationId,
            ProposedAction requestedAction
    ) {
        PreparedExecution prepared = transactionTemplate.execute(status ->
                prepareExecution(conversationId, requestedAction)
        );
        if (prepared == null || !prepared.shouldExecute()) {
            return;
        }
        if (prepared.actionType() == ActionType.REATTEMPT
                && !confirmServiceabilityBeforeTmsWrite(prepared)) {
            return;
        }

        try {
            String response = executeTmsWrite(prepared);
            completeExecution(
                    prepared.executionId(),
                    ActionStatus.SUCCESS,
                    response,
                    null
            );
        } catch (TmsRequestTimeoutException | WebClientRequestException exception) {
            completeExecution(
                    prepared.executionId(),
                    ActionStatus.UNKNOWN,
                    null,
                    "TMS did not return a definitive response"
            );
            actionReconciliationService.reconcileUnknownAction(prepared.executionId());
        } catch (WebClientResponseException exception) {
            boolean possiblyAccepted = exception.getStatusCode().is5xxServerError();
            completeExecution(
                    prepared.executionId(),
                    possiblyAccepted ? ActionStatus.UNKNOWN : ActionStatus.FAILED,
                    exception.getResponseBodyAsString(),
                    "TMS returned HTTP " + exception.getStatusCode().value()
            );
            if (possiblyAccepted) {
                actionReconciliationService.reconcileUnknownAction(prepared.executionId());
            }
        } catch (IllegalArgumentException exception) {
            completeExecution(
                    prepared.executionId(),
                    ActionStatus.FAILED,
                    null,
                    "The confirmed action details were invalid"
            );
        }
    }

    @Transactional(readOnly = true)
    public ActionExecutionResponse getActionExecution(Long id) {
        return actionExecutionRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ActionExecutionNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public java.util.List<ActionExecutionResponse> getConversationExecutions(
            Long conversationId
    ) {
        if (!conversationRepository.existsById(conversationId)) {
            throw new com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException(
                    "Conversation not found"
            );
        }
        return actionExecutionRepository
                .findByConversation_IdOrderByCreatedAtDesc(conversationId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationActionTimelineResponse getConversationActionTimeline(
            Long conversationId
    ) {
        java.util.List<ConversationActionTimelineItem> actions =
                getConversationExecutions(conversationId).stream()
                        .sorted(Comparator.comparing(ActionExecutionResponse::createdAt))
                        .map(execution -> new ConversationActionTimelineItem(
                                execution.actionType(),
                                execution.status(),
                                execution.createdAt()
                        ))
                        .toList();
        return new ConversationActionTimelineResponse(actions);
    }

    @Transactional
    public ActionExecutionResponse reconcileUnknownAction(
            Long id,
            ActionReconciliationOutcome outcome
    ) {
        ActionExecutionEntity execution = actionExecutionRepository.findById(id)
                .orElseThrow(() -> new ActionExecutionNotFoundException(id));
        if (execution.getStatus() != ActionStatus.UNKNOWN || outcome == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only an unknown action can be manually reconciled"
            );
        }
        ConversationEntity conversation = conversationRepository
                .findByIdForUpdate(execution.getConversation().getId())
                .orElseThrow(() -> new com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException(
                        "Conversation not found"
                ));
        if (conversation.getState() != ConversationState.ACTION_UNKNOWN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not awaiting action reconciliation"
            );
        }

        if (outcome == ActionReconciliationOutcome.CONFIRMED_SUCCESS) {
            execution.setStatus(ActionStatus.SUCCESS);
            execution.setErrorMessage("Manually reconciled as confirmed success by OPS");
            conversation.setState(ConversationState.RESOLVED);
            confirmationService.clearPendingAction(conversation);
            saveAiMessage(conversation, customerResponse(ActionStatus.SUCCESS));
        } else {
            execution.setStatus(ActionStatus.FAILED);
            execution.setErrorMessage("Manually reconciled as not applied by OPS");
            conversation.setState(ConversationState.AWAITING_CUSTOMER);
            confirmationService.clearPendingAction(conversation);
            saveAiMessage(conversation, customerResponse(ActionStatus.FAILED));
        }
        return toResponse(execution);
    }

    private PreparedExecution prepareExecution(
            Long conversationId,
            ProposedAction requestedAction
    ) {
        ConversationEntity conversation = conversationRepository
                .findByIdForUpdate(conversationId)
                .orElseThrow(() -> new com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException(
                        "Conversation not found"
                ));
        if (conversation.isHumanTakeover()
                || conversation.getState() == ConversationState.CLOSED
                || conversation.getState() == ConversationState.OPTED_OUT
                || conversation.getState() == ConversationState.HUMAN_HANDOFF) {
            conversation.setState(ConversationState.HUMAN_HANDOFF);
            return null;
        }
        if (conversation.getState() != ConversationState.EXECUTING_ACTION
                || requestedAction == null
                || conversation.getPendingAction() != requestedAction) {
            throw new IllegalStateException(
                    "Action execution requires a matching confirmed pending action"
            );
        }
        boolean explicitlyConfirmed = messageRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(conversationId)
                .stream()
                .filter(message -> message.getSender() == MessageSender.CUSTOMER)
                .reduce((first, second) -> second)
                .map(message -> confirmationService.isExplicitConfirmation(
                        message.getContent()
                ))
                .orElse(false);
        if (!explicitlyConfirmed) {
            throw new IllegalStateException(
                    "Action execution requires an explicit customer confirmation"
            );
        }
        ActionType actionType = actionType(requestedAction);
        if (requestedAction == ProposedAction.SWITCH_PAYMENT_MODE
                && !"COD".equalsIgnoreCase(
                        conversation.getNdrEvent().getShipment().getPaymentMode()
                )) {
            return rejectBeforeExecution(
                    conversation,
                    actionType,
                    "Payment mode can only be switched from COD"
            );
        }
        final JsonNode pendingDetails;
        try {
            pendingDetails = parsePendingDetails(conversation.getPendingActionDetails());
        } catch (IllegalStateException invalidDetails) {
            return rejectBeforeExecution(
                    conversation,
                    actionType,
                    "Confirmed action details are invalid"
            );
        }
        if (!requestedAction.name().equals(
                pendingDetails.path("action").asString("")
        )) {
            return rejectBeforeExecution(
                    conversation,
                    actionType,
                    "Confirmed action does not match the stored request"
            );
        }
        String requestId = pendingDetails.path("requestId").asString("");
        final UUID parsedRequestId;
        try {
            parsedRequestId = UUID.fromString(requestId);
        } catch (IllegalArgumentException exception) {
            return rejectBeforeExecution(
                    conversation,
                    actionType,
                    "Confirmed action has no valid idempotency identifier"
            );
        }
        String idempotencyKey = "ndrrescue-" + parsedRequestId;
        var existing = actionExecutionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            applyExistingStatus(conversation, existing.get());
            return new PreparedExecution(
                    existing.get().getId(),
                    existing.get().getAwb(),
                    existing.get().getActionType(),
                    null,
                    idempotencyKey,
                    false
            );
        }

        Object request = buildRequest(requestedAction, pendingDetails);
        final String requestPayload;
        try {
            requestPayload = objectMapper.writeValueAsString(request);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize TMS request", exception);
        }

        ActionExecutionEntity execution = newExecution(
                conversation,
                actionType,
                idempotencyKey,
                requestPayload
        );
        execution.setStatus(ActionStatus.IN_PROGRESS);
        execution = actionExecutionRepository.saveAndFlush(execution);
        saveAiMessage(conversation, customerResponse(ActionStatus.IN_PROGRESS));
        return new PreparedExecution(
                execution.getId(),
                execution.getAwb(),
                actionType,
                request,
                idempotencyKey,
                true
        );
    }

    private boolean confirmServiceabilityBeforeTmsWrite(PreparedExecution prepared) {
        return Boolean.TRUE.equals(transactionTemplate.execute(transactionStatus -> {
            ActionExecutionEntity execution = actionExecutionRepository
                    .findById(prepared.executionId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Action execution record disappeared"
                    ));
            ConversationEntity conversation = conversationRepository
                    .findByIdForUpdate(execution.getConversation().getId())
                    .orElseThrow(() -> new com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException(
                            "Conversation not found"
                    ));
            ServiceabilityResponse serviceability = serviceabilityService.checkForDelivery(
                    conversation.getNdrEvent().getShipment().getPincode(),
                    ServiceabilityService.DEMO_CARRIER
            );
            if (serviceability.status() == ServiceabilityStatus.SERVICEABLE) {
                return true;
            }

            execution.setStatus(ActionStatus.FAILED);
            execution.setErrorMessage(
                    "Redelivery blocked because serviceability is not confirmed"
            );
            conversation.setStateBeforeHumanHandoff(ConversationState.AWAITING_CUSTOMER);
            conversation.setHumanTakeover(true);
            conversation.setState(ConversationState.HUMAN_HANDOFF);
            confirmationService.clearPendingAction(conversation);
            saveAiMessage(
                    conversation,
                    ServiceabilityMessages.customerReply(
                            serviceability,
                            conversation.getLanguage()
                    )
            );
            return false;
        }));
    }

    private PreparedExecution rejectBeforeExecution(
            ConversationEntity conversation,
            ActionType actionType,
            String errorMessage
    ) {
        String idempotencyKey = "ndrrescue-" + UUID.randomUUID();
        ActionExecutionEntity failed = newExecution(
                conversation,
                actionType,
                idempotencyKey,
                "{}"
        );
        failed.setStatus(ActionStatus.FAILED);
        failed.setErrorMessage(errorMessage);
        failed = actionExecutionRepository.saveAndFlush(failed);
        conversation.setState(ConversationState.AWAITING_CUSTOMER);
        confirmationService.clearPendingAction(conversation);
        saveAiMessage(conversation, customerResponse(ActionStatus.FAILED));
        return new PreparedExecution(
                failed.getId(),
                failed.getAwb(),
                actionType,
                null,
                idempotencyKey,
                false
        );
    }

    private void completeExecution(
            Long executionId,
            ActionStatus status,
            String responsePayload,
            String errorMessage
    ) {
        transactionTemplate.executeWithoutResult(transactionStatus -> {
            ActionExecutionEntity execution = actionExecutionRepository.findById(executionId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Action execution record disappeared"
                    ));
            ConversationEntity conversation = conversationRepository
                    .findByIdForUpdate(execution.getConversation().getId())
                    .orElseThrow(() -> new com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException(
                            "Conversation not found"
                    ));
            execution.setStatus(status);
            execution.setResponsePayload(responsePayload == null
                    ? null
                    : piiRedactor.redact(
                            responsePayload,
                            false,
                            conversation.getNdrEvent().getShipment().getCustomerName()
                    ));
            execution.setErrorMessage(errorMessage);

            if (status == ActionStatus.SUCCESS) {
                conversation.setState(ConversationState.RESOLVED);
                confirmationService.clearPendingAction(conversation);
                saveAiMessage(conversation, customerResponse(ActionStatus.SUCCESS));
            } else if (status == ActionStatus.UNKNOWN) {
                conversation.setState(ConversationState.ACTION_UNKNOWN);
                saveAiMessage(conversation, customerResponse(ActionStatus.UNKNOWN));
            } else {
                conversation.setState(ConversationState.AWAITING_CUSTOMER);
                confirmationService.clearPendingAction(conversation);
                saveAiMessage(conversation, customerResponse(ActionStatus.FAILED));
            }
        });
    }

    private Object buildRequest(ProposedAction action, JsonNode pendingDetails) {
        return switch (action) {
            case REATTEMPT -> new ReattemptRequest(
                    pendingDetails.path("date").asString(""),
                    pendingDetails.path("slot").asString(""),
                    pendingDetails.path("note").asString("")
            );
            case UPDATE_ADDRESS -> new AddressCorrectionRequest(
                    pendingDetails.path("line1").asString(""),
                    pendingDetails.path("landmark").asString(""),
                    pendingDetails.path("city").asString(""),
                    pendingDetails.path("pincode").asString("")
            );
            case SWITCH_PAYMENT_MODE -> new PaymentSwitchRequest("prepaid");
            case RTO -> new RtoRequest("Customer requested return");
            case NONE -> throw new IllegalStateException("No action is pending");
        };
    }

    private String executeTmsWrite(PreparedExecution prepared) {
        return switch (prepared.actionType()) {
            case REATTEMPT -> reattemptActionService.execute(
                    prepared.awb(),
                    (ReattemptRequest) prepared.request(),
                    prepared.idempotencyKey()
            );
            case ADDRESS_CORRECTION -> addressCorrectionActionService.execute(
                    prepared.awb(),
                    (AddressCorrectionRequest) prepared.request(),
                    prepared.idempotencyKey()
            );
            case PAYMENT_SWITCH -> paymentSwitchActionService.execute(
                    prepared.awb(),
                    prepared.idempotencyKey()
            );
            case RTO -> rtoActionService.execute(
                    prepared.awb(),
                    prepared.idempotencyKey()
            );
        };
    }

    private String customerResponse(ActionStatus status) {
        return switch (status) {
            case SUCCESS -> "Your request has been successfully processed.";
            case FAILED -> "We couldn't process your request. Our team can help.";
            case UNKNOWN -> "We're checking the status of your request.";
            case IN_PROGRESS -> "Your request is being processed.";
            case PENDING -> "Your request is waiting to be processed.";
        };
    }

    private void applyExistingStatus(
            ConversationEntity conversation,
            ActionExecutionEntity existing
    ) {
        if (existing.getStatus() == ActionStatus.SUCCESS) {
            conversation.setState(ConversationState.RESOLVED);
            confirmationService.clearPendingAction(conversation);
        } else if (existing.getStatus() == ActionStatus.UNKNOWN
                || existing.getStatus() == ActionStatus.IN_PROGRESS) {
            conversation.setState(ConversationState.ACTION_UNKNOWN);
        } else if (existing.getStatus() == ActionStatus.FAILED) {
            conversation.setState(ConversationState.AWAITING_CUSTOMER);
            confirmationService.clearPendingAction(conversation);
        }
    }

    private ActionExecutionEntity newExecution(
            ConversationEntity conversation,
            ActionType actionType,
            String idempotencyKey,
            String requestPayload
    ) {
        ActionExecutionEntity execution = new ActionExecutionEntity();
        execution.setConversation(conversation);
        execution.setAwb(conversation.getNdrEvent().getShipment().getAwb());
        execution.setActionType(actionType);
        execution.setIdempotencyKey(idempotencyKey);
        execution.setRequestPayload(requestPayload);
        return execution;
    }

    private JsonNode parsePendingDetails(String details) {
        if (details == null || details.isBlank()) {
            throw new IllegalStateException("Confirmed action details are missing");
        }
        try {
            JsonNode parsed = objectMapper.readTree(details);
            if (parsed == null || !parsed.isObject()) {
                throw new IllegalStateException("Confirmed action details are invalid");
            }
            return parsed;
        } catch (JacksonException exception) {
            throw new IllegalStateException("Confirmed action details are invalid", exception);
        }
    }

    private ActionType actionType(ProposedAction action) {
        return switch (action) {
            case REATTEMPT -> ActionType.REATTEMPT;
            case UPDATE_ADDRESS -> ActionType.ADDRESS_CORRECTION;
            case SWITCH_PAYMENT_MODE -> ActionType.PAYMENT_SWITCH;
            case RTO -> ActionType.RTO;
            case NONE -> throw new IllegalStateException("No action is pending");
        };
    }

    private void saveAiMessage(ConversationEntity conversation, String content) {
        MessageEntity message = new MessageEntity();
        message.setConversation(conversation);
        message.setSender(MessageSender.AI);
        message.setContent(content);
        messageRepository.save(message);
    }

    private ActionExecutionResponse toResponse(ActionExecutionEntity entity) {
        return new ActionExecutionResponse(
                entity.getId(),
                entity.getConversation().getId(),
                entity.getAwb(),
                entity.getActionType(),
                entity.getStatus(),
                entity.getIdempotencyKey(),
                entity.getRequestPayload(),
                entity.getResponsePayload(),
                entity.getErrorMessage(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private record PreparedExecution(
            Long executionId,
            String awb,
            ActionType actionType,
            Object request,
            String idempotencyKey,
            boolean shouldExecute
    ) {
    }
}
