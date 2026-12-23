package com.dellivery.ndrrescue.ai.service;

import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.action.service.ReattemptScheduleParser;
import com.dellivery.ndrrescue.ai.client.LlmClient;
import com.dellivery.ndrrescue.ai.client.LlmProviderException;
import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConfirmationService;
import com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AiConversationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final LlmClient llmClient;
    private final ConversationDecisionValidator decisionValidator;
    private final ConversationPiiRedactor piiRedactor;
    private final ConfirmationService confirmationService;
    private final ReattemptScheduleParser reattemptScheduleParser;

    public AiConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            LlmClient llmClient,
            ConversationDecisionValidator decisionValidator,
            ConversationPiiRedactor piiRedactor,
            ConfirmationService confirmationService,
            ReattemptScheduleParser reattemptScheduleParser
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.llmClient = llmClient;
        this.decisionValidator = decisionValidator;
        this.piiRedactor = piiRedactor;
        this.confirmationService = confirmationService;
        this.reattemptScheduleParser = reattemptScheduleParser;
    }

    @Transactional
    public ConversationEntity processCustomerMessage(
            Long conversationId,
            Long customerMessageId,
            String text
    ) {
        ConversationEntity conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        ensureAcceptingMessages(conversation);
        if (customerMessageId == null) {
            throw new IllegalArgumentException("Saved customer message ID is required");
        }

        List<MessageEntity> history =
                messageRepository.findByConversation_IdOrderByCreatedAtAscIdAsc(conversationId);
        ConversationContext context = buildContext(
                conversation,
                history.stream()
                        .filter(message -> !Objects.equals(
                                message.getId(),
                                customerMessageId
                        ))
                        .toList()
        );

        String safeCustomerMessage = piiRedactor.redact(
                text,
                conversation.getPendingAction() == ProposedAction.UPDATE_ADDRESS,
                conversation.getNdrEvent().getShipment().getCustomerName()
        );
        Optional<ConversationDecision> controlDecision =
                confirmationService.interpretControlMessage(conversation, text);
        ConversationDecision decision;
        boolean usedFallback = false;
        if (controlDecision.isPresent()) {
            decision = controlDecision.get();
        } else {
            try {
                decision = llmClient.generateDecision(context, safeCustomerMessage);
            } catch (LlmProviderException exception) {
                decision = fallbackDecision(context.preferredLanguage());
                usedFallback = true;
            }
        }
        decision = decisionValidator.validate(decision, context, text);
        Optional<ReattemptRequest> reattemptRequest = Optional.empty();
        if (controlDecision.isEmpty()
                && !usedFallback
                && decision.proposedAction() == ProposedAction.REATTEMPT
                && decision.requiresConfirmation()) {
            reattemptRequest = reattemptScheduleParser.parse(text);
            if (reattemptRequest.isPresent()) {
                decision = withReply(
                        decision,
                        reattemptScheduleParser.confirmationPrompt(
                                decision.language(),
                                reattemptRequest.get()
                        )
                );
            } else {
                decision = detailsClarification(decision);
                confirmationService.clearPendingAction(conversation);
                conversation.setState(ConversationState.AWAITING_CUSTOMER);
            }
        }

        MessageEntity aiMessage = new MessageEntity();
        aiMessage.setConversation(conversation);
        aiMessage.setSender(MessageSender.AI);
        aiMessage.setContent(decision.reply());
        messageRepository.save(aiMessage);

        if (controlDecision.isEmpty() && !usedFallback) {
            updateConversationState(
                    conversation,
                    context,
                    decision,
                    safeCustomerMessage,
                    reattemptRequest
            );
        }
        return conversation;
    }

    private ConversationContext buildContext(
            ConversationEntity conversation,
            List<MessageEntity> history
    ) {
        var ndr = conversation.getNdrEvent();
        var shipment = ndr.getShipment();
        List<ConversationContext.ConversationHistoryMessage> previousMessages = history.stream()
                .map(message -> new ConversationContext.ConversationHistoryMessage(
                        message.getSender().name(),
                        piiRedactor.redact(
                                message.getContent(),
                                conversation.getPendingAction()
                                        == ProposedAction.UPDATE_ADDRESS,
                                shipment.getCustomerName()
                        )
                ))
                .toList();
        String pendingActionDetails = conversation.getPendingAction()
                == ProposedAction.UPDATE_ADDRESS
                        ? "Corrected address details withheld."
                        : conversation.getPendingActionDetails();

        return new ConversationContext(
                ndr.getReasonCode(),
                piiRedactor.redact(ndr.getCourierRemark(), false, shipment.getCustomerName()),
                ndr.getAttemptNo() == null ? 0 : ndr.getAttemptNo(),
                shipment.getPaymentMode(),
                preferredLanguage(conversation, shipment.getPreferredLanguage()),
                conversation.getState().name(),
                conversation.getPendingAction(),
                pendingActionDetails,
                previousMessages
        );
    }

    private void updateConversationState(
            ConversationEntity conversation,
            ConversationContext context,
            ConversationDecision decision,
            String safeCustomerMessage,
            Optional<ReattemptRequest> reattemptRequest
    ) {
        if (decision.intent() == CustomerIntent.OPT_OUT) {
            conversation.setState(ConversationState.OPTED_OUT);
            confirmationService.clearPendingAction(conversation);
            return;
        }
        if (decision.intent() == CustomerIntent.REFUSAL
                || decision.intent() == CustomerIntent.ABUSIVE) {
            conversation.setState(ConversationState.CLOSED);
            confirmationService.clearPendingAction(conversation);
            return;
        }
        if (decision.intent() == CustomerIntent.CONFIRM_REATTEMPT
                && "AWAITING_CONFIRMATION".equals(context.conversationState())
                && context.pendingAction() != null
                && !decision.requiresConfirmation()) {
            confirmationService.confirm(
                    conversation,
                    context.pendingAction(),
                    context.pendingActionDetails()
            );
            return;
        }

        switch (decision.intent()) {
            case REQUEST_NEW_SLOT -> {
                if (decision.proposedAction() == ProposedAction.REATTEMPT
                        && reattemptRequest.isPresent()) {
                    confirmationService.proposeReattempt(
                            conversation,
                            reattemptRequest.get()
                    );
                }
            }
            case SWITCH_TO_PREPAID, REQUEST_RTO ->
                    confirmationService.propose(
                            conversation,
                            decision.proposedAction(),
                            safeCustomerMessage
                    );
            case ADDRESS_CORRECTION ->
                    confirmationService.collectInformation(
                            conversation,
                            decision.proposedAction(),
                            safeCustomerMessage
                    );
            case CONFIRM_REATTEMPT ->
                    reattemptRequest.ifPresentOrElse(
                            request -> confirmationService.proposeReattempt(
                                    conversation,
                                    request
                            ),
                            () -> confirmationService.propose(
                                    conversation,
                                    decision.proposedAction(),
                                    safeCustomerMessage
                            )
                    );
            default -> {
            }
        }
    }

    private ConversationDecision withReply(
            ConversationDecision decision,
            String reply
    ) {
        return new ConversationDecision(
                reply,
                decision.intent(),
                decision.proposedAction(),
                decision.requiresConfirmation(),
                decision.conversationComplete(),
                decision.language(),
                decision.confidence()
        );
    }

    private ConversationDecision detailsClarification(ConversationDecision decision) {
        return new ConversationDecision(
                reattemptScheduleParser.detailsPrompt(decision.language()),
                CustomerIntent.OTHER,
                ProposedAction.NONE,
                false,
                false,
                decision.language(),
                decision.confidence()
        );
    }

    private String preferredLanguage(
            ConversationEntity conversation,
            String shipmentLanguage
    ) {
        String language = conversation.getLanguage();
        if (language != null && !language.isBlank()) {
            return language;
        }
        return shipmentLanguage == null || shipmentLanguage.isBlank()
                ? "en"
                : shipmentLanguage;
    }

    private ConversationDecision fallbackDecision(String language) {
        String normalizedLanguage = language == null
                ? "en"
                : language.trim().toLowerCase(java.util.Locale.ROOT);
        String reply = switch (normalizedLanguage) {
            case "hi", "hindi" ->
                    "माफ़ कीजिए, डिलीवरी सहायक अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर प्रयास करें।";
            case "hinglish" ->
                    "Sorry, delivery assistant abhi available nahi hai. Thodi der baad phir try karein.";
            case "ta", "tamil" ->
                    "மன்னிக்கவும், டெலிவரி உதவியாளர் இப்போது கிடைக்கவில்லை. சிறிது நேரம் கழித்து முயற்சிக்கவும்.";
            default ->
                    "Sorry, the delivery assistant is temporarily unavailable. Please try again shortly.";
        };
        return new ConversationDecision(
                reply,
                CustomerIntent.OTHER,
                ProposedAction.NONE,
                false,
                false,
                switch (normalizedLanguage) {
                    case "hi", "hindi" -> "hi";
                    case "hinglish" -> "hinglish";
                    case "ta", "tamil" -> "ta";
                    default -> "en";
                },
                1.0
        );
    }

    private void ensureAcceptingMessages(ConversationEntity conversation) {
        if (conversation.getState() == ConversationState.CLOSED
                || conversation.getState() == ConversationState.RESOLVED
                || conversation.getState() == ConversationState.OPTED_OUT
                || conversation.getState() == ConversationState.HUMAN_HANDOFF
                || conversation.isHumanTakeover()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not accepting customer messages"
            );
        }
    }
}
