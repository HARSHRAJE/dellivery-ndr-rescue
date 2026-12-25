package com.dellivery.ndrrescue.ai.service;

import com.dellivery.ndrrescue.agent.language.CustomerLanguage;
import com.dellivery.ndrrescue.agent.language.LanguageScriptValidator;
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
import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import com.dellivery.ndrrescue.serviceability.service.ServiceabilityMessages;
import com.dellivery.ndrrescue.serviceability.service.ServiceabilityService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AiConversationService {

    private static final int MAX_CONTEXT_HISTORY_MESSAGES = 20;
    private static final int MAX_CONTEXT_HISTORY_CHARACTERS = 12_000;
    private static final int MAX_CONTEXT_VALUE_CHARACTERS = 2_000;
    private static final Pattern LIVE_STATUS_QUESTION = Pattern.compile(
            "(?iu)(?:\\b(?:where\\s+(?:is|are)|where's|track(?:ing)?|"
                    + "(?:delivery|shipment|order)\\s+status|"
                    + "(?:delivery|shipment|order)\\s+update|current\\s+status|"
                    + "when\\s+will\\s+(?:it|my\\s+(?:order|parcel|shipment))\\s+arrive|"
                    + "has\\s+(?:it|my\\s+(?:order|parcel|shipment))\\s+"
                    + "(?:arrived|been\\s+delivered)|"
                    + "(?:status\\s+kya|parcel\\s+kahan|track\\s+karo))\\b|(?:"
                    + "कहाँ|कहां|ट्रैक|स्थिति|कब\\s+(?:आएगा|मिलेगा)|"
                    + "पहुंचा|पहुंची|எங்கே|நிலை|டிராக்|"
                    + "எப்போது\\s+(?:வரும்|வந்தது)|வந்ததா))"
    );
    private static final Pattern REATTEMPT_REQUEST = Pattern.compile(
            "(?iu)(?:\\b(?:redelivery|redeliver|re-deliver|reattempt|re-attempt|"
                    + "reschedule|another\\s+(?:delivery|attempt)|deliver\\s+again|"
                    + "try\\s+again|tomorrow|day\\s+after\\s+tomorrow)\\b|"
                    + "दोबारा|फिर\\s+से|कल|மீண்டும்|நாளை)"
    );
    private static final Logger logger = LoggerFactory.getLogger(AiConversationService.class);

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final LlmClient llmClient;
    private final ConversationDecisionValidator decisionValidator;
    private final ConversationPiiRedactor piiRedactor;
    private final ConfirmationService confirmationService;
    private final ReattemptScheduleParser reattemptScheduleParser;
    private final ServiceabilityService serviceabilityService;
    private final LanguageScriptValidator languageScriptValidator;

    public AiConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            LlmClient llmClient,
            ConversationDecisionValidator decisionValidator,
            ConversationPiiRedactor piiRedactor,
            ConfirmationService confirmationService,
            ReattemptScheduleParser reattemptScheduleParser,
            ServiceabilityService serviceabilityService,
            LanguageScriptValidator languageScriptValidator
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.llmClient = llmClient;
        this.decisionValidator = decisionValidator;
        this.piiRedactor = piiRedactor;
        this.confirmationService = confirmationService;
        this.reattemptScheduleParser = reattemptScheduleParser;
        this.serviceabilityService = serviceabilityService;
        this.languageScriptValidator = languageScriptValidator;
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
                messageRepository.findByConversation_IdOrderByCreatedAtDescIdDesc(
                        conversationId,
                        PageRequest.of(0, MAX_CONTEXT_HISTORY_MESSAGES + 1)
                );
        ConversationContext context = buildContext(
                conversation,
                history.stream()
                        .filter(message -> !Objects.equals(
                                message.getId(),
                                customerMessageId
                        ))
                        .toList()
        );
        ServiceabilityResponse serviceability = context.serviceability();

        String safeCustomerMessage = piiRedactor.redact(
                text,
                conversation.getPendingAction() == ProposedAction.UPDATE_ADDRESS,
                conversation.getNdrEvent().getShipment().getCustomerName()
        );
        Optional<ConversationDecision> controlDecision =
                confirmationService.interpretControlMessage(conversation, text);
        ConversationDecision decision;
        boolean usedFallback = false;
        if (controlDecision.isPresent()
                && isUnsafeReattempt(controlDecision.get(), serviceability)) {
            decision = serviceabilityHandoffDecision(
                    conversation,
                    serviceability,
                    controlDecision.get().language()
            );
        } else if (controlDecision.isPresent()) {
            decision = controlDecision.get();
        } else if (isLiveStatusQuestion(text)) {
            decision = liveStatusDecision(context.preferredLanguage());
        } else if (serviceability.status() != ServiceabilityStatus.SERVICEABLE
                && isReattemptRequest(text)) {
            decision = serviceabilityHandoffDecision(
                    conversation,
                    serviceability,
                    context.preferredLanguage()
            );
        } else {
            try {
                decision = llmClient.generateDecision(context, safeCustomerMessage);
                CustomerLanguage language =
                        CustomerLanguage.fromCode(context.preferredLanguage());
                if (!isValidScript(decision, language)) {
                    logger.warn(
                            "LLM response used the wrong script; retrying once; conversationId={}",
                            conversationId
                    );
                    decision = llmClient.generateDecision(
                            context,
                            safeCustomerMessage,
                            languageScriptValidator.correctionInstruction(language)
                    );
                    if (!isValidScript(decision, language)) {
                        logger.warn(
                                "LLM response still used the wrong script; "
                                        + "using localized fallback; conversationId={}",
                                conversationId
                        );
                        decision = fallbackDecision(language.getCode());
                        usedFallback = true;
                    }
                }
                if (!usedFallback) {
                    decision = withLanguage(decision, language.getCode());
                }
            } catch (LlmProviderException exception) {
                logger.warn(
                        "LLM provider request failed; conversationId={}",
                        conversationId
                );
                decision = fallbackDecision(context.preferredLanguage());
                usedFallback = true;
            }
        }
        try {
            decision = decisionValidator.validate(decision, context, text);
        } catch (IllegalStateException exception) {
            if (controlDecision.isPresent()) {
                throw exception;
            }
            logger.warn(
                    "Rejected unsafe LLM decision; conversationId={}, reason={}",
                    conversationId,
                    exception.getMessage()
            );
            decision = fallbackDecision(context.preferredLanguage());
            usedFallback = true;
        }
        if (controlDecision.isEmpty()
                && !usedFallback
                && isUnsafeReattempt(decision, serviceability)) {
            decision = serviceabilityHandoffDecision(
                    conversation,
                    serviceability,
                    decision.language()
            );
        }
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
        if (decision.proposedAction() == ProposedAction.REATTEMPT
                && serviceability.status() == ServiceabilityStatus.SERVICEABLE
                && !decision.reply().toLowerCase(java.util.Locale.ROOT).contains("demo")
                && !decision.reply().toLowerCase(java.util.Locale.ROOT)
                        .contains("verified courier coverage")) {
            decision = withReply(
                    decision,
                    ServiceabilityMessages.serviceableQualifier(
                            serviceability,
                            decision.language()
                    ) + " " + decision.reply()
            );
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
        List<ConversationContext.ConversationHistoryMessage> previousMessages =
                recentHistory(conversation, shipment.getCustomerName(), history);
        String pendingActionDetails = conversation.getPendingAction()
                == ProposedAction.UPDATE_ADDRESS
                        ? "Corrected address details withheld."
                        : conversation.getPendingActionDetails();

        return new ConversationContext(
                boundedContextValue(ndr.getReasonCode()),
                boundedContextValue(piiRedactor.redact(
                        ndr.getCourierRemark(),
                        false,
                        shipment.getCustomerName()
                )),
                ndr.getAttemptNo() == null ? 0 : ndr.getAttemptNo(),
                boundedContextValue(shipment.getPaymentMode()),
                boundedContextValue(preferredLanguage(
                        conversation,
                        shipment.getPreferredLanguage()
                )),
                conversation.getState().name(),
                conversation.getPendingAction(),
                pendingActionDetails,
                previousMessages,
                serviceabilityService.checkForDelivery(
                        shipment.getPincode(),
                        ServiceabilityService.DEMO_CARRIER
                )
        );
    }

    private boolean isUnsafeReattempt(
            ConversationDecision decision,
            ServiceabilityResponse serviceability
    ) {
        return serviceability.status() != ServiceabilityStatus.SERVICEABLE
                && (decision.proposedAction() == ProposedAction.REATTEMPT
                || decision.intent() == CustomerIntent.REQUEST_NEW_SLOT);
    }

    private ConversationDecision serviceabilityHandoffDecision(
            ConversationEntity conversation,
            ServiceabilityResponse serviceability,
            String language
    ) {
        confirmationService.clearPendingAction(conversation);
        conversation.setStateBeforeHumanHandoff(ConversationState.AWAITING_CUSTOMER);
        conversation.setHumanTakeover(true);
        conversation.setState(ConversationState.HUMAN_HANDOFF);
        return new ConversationDecision(
                ServiceabilityMessages.customerReply(serviceability, language),
                CustomerIntent.OTHER,
                ProposedAction.NONE,
                false,
                false,
                normalizeLanguage(language),
                1.0
        );
    }

    private String boundedContextValue(String value) {
        if (value == null || value.length() <= MAX_CONTEXT_VALUE_CHARACTERS) {
            return value;
        }
        return value.substring(0, safeEndIndex(value, MAX_CONTEXT_VALUE_CHARACTERS));
    }

    private List<ConversationContext.ConversationHistoryMessage> recentHistory(
            ConversationEntity conversation,
            String customerName,
            List<MessageEntity> latestMessages
    ) {
        List<ConversationContext.ConversationHistoryMessage> recent = new ArrayList<>();
        int remainingCharacters = MAX_CONTEXT_HISTORY_CHARACTERS;
        for (MessageEntity message : latestMessages) {
            if (recent.size() >= MAX_CONTEXT_HISTORY_MESSAGES) {
                break;
            }
            String text = piiRedactor.redact(
                    message.getContent(),
                    conversation.getPendingAction() == ProposedAction.UPDATE_ADDRESS,
                    customerName
            );
            if (text == null) {
                continue;
            }
            int messageOverhead = message.getSender().name().length() + 2;
            int availableCharacters = remainingCharacters - messageOverhead;
            if (availableCharacters <= 0) {
                break;
            }
            if (text.length() > availableCharacters) {
                text = text.substring(
                        0,
                        safeEndIndex(text, availableCharacters)
                );
            }
            recent.add(new ConversationContext.ConversationHistoryMessage(
                    message.getSender().name(),
                    text
            ));
            remainingCharacters -= text.length() + messageOverhead;
            if (remainingCharacters <= 0) {
                break;
            }
        }
        Collections.reverse(recent);
        return List.copyOf(recent);
    }

    private int safeEndIndex(String text, int requestedIndex) {
        if (requestedIndex > 0
                && requestedIndex < text.length()
                && Character.isHighSurrogate(text.charAt(requestedIndex - 1))
                && Character.isLowSurrogate(text.charAt(requestedIndex))) {
            return requestedIndex - 1;
        }
        return requestedIndex;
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

    private ConversationDecision withLanguage(
            ConversationDecision decision,
            String language
    ) {
        return new ConversationDecision(
                decision.reply(),
                decision.intent(),
                decision.proposedAction(),
                decision.requiresConfirmation(),
                decision.conversationComplete(),
                language,
                decision.confidence()
        );
    }

    private boolean isValidScript(
            ConversationDecision decision,
            CustomerLanguage language
    ) {
        return decision != null
                && languageScriptValidator.isValid(decision.reply(), language);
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

    private ConversationDecision liveStatusDecision(String language) {
        String normalizedLanguage = normalizeLanguage(language);
        String reply = switch (normalizedLanguage) {
            case "hi" ->
                    "मेरे पास लाइव ट्रैकिंग जानकारी नहीं है, इसलिए मैं पार्सल की वर्तमान स्थिति की पुष्टि नहीं कर सकता। OPS टीम नवीनतम जानकारी जाँच सकती है।";
            case "hinglish" ->
                    "Mere paas live tracking update nahi hai, isliye main parcel ka current status confirm nahi kar sakta. OPS team latest update check kar sakti hai.";
            case "ta" ->
                    "என்னிடம் நேரடி கண்காணிப்பு தகவல் இல்லை; எனவே பார்சலின் தற்போதைய நிலையை உறுதிப்படுத்த முடியாது. OPS குழு சமீபத்திய தகவலைச் சரிபார்க்கலாம்.";
            default ->
                    "I don't have live tracking data here, so I can't confirm the parcel's current status. An OPS representative can check the latest update.";
        };
        return new ConversationDecision(
                reply,
                CustomerIntent.ASK_QUESTION,
                ProposedAction.NONE,
                false,
                false,
                normalizedLanguage,
                1.0
        );
    }

    private String normalizeLanguage(String language) {
        if (language == null) {
            return "en";
        }
        return switch (language.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "hi", "hindi" -> "hi";
            case "hinglish" -> "hinglish";
            case "ta", "tamil" -> "ta";
            default -> "en";
        };
    }

    private boolean isLiveStatusQuestion(String message) {
        return message != null && LIVE_STATUS_QUESTION.matcher(message).find();
    }

    private boolean isReattemptRequest(String message) {
        return message != null && REATTEMPT_REQUEST.matcher(message).find();
    }

    private void ensureAcceptingMessages(ConversationEntity conversation) {
        if (conversation.getState() == ConversationState.CLOSED
                || conversation.getState() == ConversationState.RESOLVED
                || conversation.getState() == ConversationState.OPTED_OUT
                || conversation.getState() == ConversationState.HUMAN_HANDOFF
                || conversation.getState() == ConversationState.ACTION_UNKNOWN
                || conversation.getState() == ConversationState.EXECUTING_ACTION
                || conversation.isHumanTakeover()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not accepting customer messages"
            );
        }
    }
}
