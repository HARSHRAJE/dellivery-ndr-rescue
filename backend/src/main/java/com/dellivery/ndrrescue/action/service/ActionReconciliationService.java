package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.entity.ActionExecutionEntity;
import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.enums.ActionType;
import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.ai.service.ConversationPiiRedactor;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConfirmationService;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.core.codec.DecodingException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ActionReconciliationService {

    private static final Pattern POSITIVE_OUTCOME = Pattern.compile(
            "\\b(success|successful|succeeded|completed|accepted|scheduled|updated|processed|initiated|confirmed)\\b"
    );
    private static final Pattern NEGATIVE_OUTCOME = Pattern.compile(
            "\\b(failed|failure|rejected|cancelled|canceled|not applied|unsuccessful|error)\\b"
    );

    private final ActionExecutionRepository actionExecutionRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final TmsClient tmsClient;
    private final ObjectMapper objectMapper;
    private final ConversationPiiRedactor piiRedactor;
    private final ConfirmationService confirmationService;
    private final TransactionTemplate transactionTemplate;

    public ActionReconciliationService(
            ActionExecutionRepository actionExecutionRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            TmsClient tmsClient,
            ObjectMapper objectMapper,
            ConversationPiiRedactor piiRedactor,
            ConfirmationService confirmationService,
            PlatformTransactionManager transactionManager
    ) {
        this.actionExecutionRepository = actionExecutionRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.tmsClient = tmsClient;
        this.objectMapper = objectMapper;
        this.piiRedactor = piiRedactor;
        this.confirmationService = confirmationService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    public void reconcileUnknownAction(Long executionId) {
        ActionSnapshot snapshot = transactionTemplate.execute(status ->
                actionExecutionRepository.findById(executionId)
                        .filter(execution -> execution.getStatus() == ActionStatus.UNKNOWN)
                        .map(execution -> new ActionSnapshot(
                                execution.getId(),
                                execution.getAwb(),
                                execution.getActionType(),
                                execution.getRequestPayload()
                        ))
                        .orElse(null)
        );
        if (snapshot == null) {
            return;
        }

        final JsonNode shipment;
        try {
            shipment = tmsClient.getShipment(snapshot.awb());
        } catch (WebClientRequestException
                | WebClientResponseException
                | DecodingException exception) {
            return;
        }
        if (shipment == null || !provesSuccess(shipment, snapshot)) {
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            ActionExecutionEntity execution = actionExecutionRepository
                    .findById(snapshot.id())
                    .orElse(null);
            if (execution == null || execution.getStatus() != ActionStatus.UNKNOWN) {
                return;
            }
            ConversationEntity conversation = conversationRepository
                    .findByIdForUpdate(execution.getConversation().getId())
                    .orElse(null);
            if (conversation == null
                    || conversation.getState() != ConversationState.ACTION_UNKNOWN) {
                return;
            }

            execution.setStatus(ActionStatus.SUCCESS);
            execution.setResponsePayload(piiRedactor.redact(
                    shipment.toString(),
                    false,
                    conversation.getNdrEvent().getShipment().getCustomerName()
            ));
            execution.setErrorMessage(null);
            conversation.setState(ConversationState.RESOLVED);
            confirmationService.clearPendingAction(conversation);
            saveAiMessage(conversation, "Your request has been successfully processed.");
        });
    }

    private boolean provesSuccess(JsonNode shipment, ActionSnapshot action) {
        final JsonNode request;
        try {
            request = objectMapper.readTree(action.requestPayload());
        } catch (JacksonException exception) {
            return false;
        }
        return hasMatchingEvidence(shipment, action.actionType(), request);
    }

    private boolean hasMatchingEvidence(
            JsonNode node,
            ActionType actionType,
            JsonNode request
    ) {
        if (node == null) {
            return false;
        }
        if (node.isObject()) {
            String evidence = flattenedObjectValues(node).toLowerCase(Locale.ROOT);
            if (isPositiveEvidence(evidence, actionType, request)) {
                return true;
            }
            for (JsonNode child : node) {
                if (child.isObject() || child.isArray()) {
                    if (hasMatchingEvidence(child, actionType, request)) {
                        return true;
                    }
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                if (hasMatchingEvidence(child, actionType, request)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String flattenedObjectValues(JsonNode object) {
        StringBuilder values = new StringBuilder();
        appendNonArrayValues(object, values);
        return values.toString();
    }

    private void appendNonArrayValues(JsonNode node, StringBuilder values) {
        if (node.isObject()) {
            for (JsonNode child : node) {
                if (!child.isArray()) {
                    appendNonArrayValues(child, values);
                }
            }
        } else if (!node.isArray()) {
            values.append(' ').append(node.asString(""));
        }
    }

    private boolean isPositiveEvidence(
            String evidence,
            ActionType actionType,
            JsonNode request
    ) {
        if (!POSITIVE_OUTCOME.matcher(evidence).find()
                || NEGATIVE_OUTCOME.matcher(evidence).find()
                || !matchesAction(evidence, actionType)) {
            return false;
        }

        return switch (actionType) {
            case REATTEMPT -> contains(evidence, request.path("date").asString(""))
                    && contains(evidence, request.path("slot").asString(""));
            case ADDRESS_CORRECTION ->
                    contains(evidence, request.path("line1").asString(""))
                            && contains(evidence, request.path("city").asString(""))
                            && contains(evidence, request.path("pincode").asString(""));
            case PAYMENT_SWITCH -> contains(evidence, "prepaid");
            case RTO -> true;
        };
    }

    private boolean matchesAction(String evidence, ActionType actionType) {
        return switch (actionType) {
            case REATTEMPT ->
                    evidence.contains("reattempt")
                            || evidence.contains("redelivery")
                            || evidence.contains("re-delivery");
            case ADDRESS_CORRECTION -> evidence.contains("address");
            case PAYMENT_SWITCH -> evidence.contains("payment");
            case RTO -> evidence.contains("rto")
                    || evidence.contains("return to origin");
        };
    }

    private boolean contains(String evidence, String expected) {
        return expected != null
                && !expected.isBlank()
                && evidence.contains(expected.toLowerCase(Locale.ROOT));
    }

    private void saveAiMessage(ConversationEntity conversation, String content) {
        MessageEntity message = new MessageEntity();
        message.setConversation(conversation);
        message.setSender(MessageSender.AI);
        message.setContent(content);
        messageRepository.save(message);
    }

    private record ActionSnapshot(
            Long id,
            String awb,
            ActionType actionType,
            String requestPayload
    ) {
    }
}
