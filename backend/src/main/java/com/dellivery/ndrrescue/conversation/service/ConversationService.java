package com.dellivery.ndrrescue.conversation.service;

import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.ConversationActionTimelineResponse;
import com.dellivery.ndrrescue.action.service.AddressCorrectionActionService;
import com.dellivery.ndrrescue.action.service.ActionExecutionService;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.dto.ConversationMessageResponse;
import com.dellivery.ndrrescue.conversation.dto.ConversationResponse;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ndr.repository.NdrEventRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final NdrEventRepository ndrEventRepository;
    private final ConversationMessageService conversationMessageService;
    private final ActionExecutionService actionExecutionService;
    private final AddressCorrectionActionService addressCorrectionActionService;
    private final ConfirmationService confirmationService;

    public ConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            NdrEventRepository ndrEventRepository,
            ConversationMessageService conversationMessageService,
            ActionExecutionService actionExecutionService,
            AddressCorrectionActionService addressCorrectionActionService,
            ConfirmationService confirmationService
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.ndrEventRepository = ndrEventRepository;
        this.conversationMessageService = conversationMessageService;
        this.actionExecutionService = actionExecutionService;
        this.addressCorrectionActionService = addressCorrectionActionService;
        this.confirmationService = confirmationService;
    }

    @Transactional
    public ConversationResponse startConversation(String ndrId) {
        NdrEventEntity ndr = ndrEventRepository.findByTmsNdrIdForUpdate(ndrId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "NDR not found"
                ));

        var existing = conversationRepository.findByNdrEvent_TmsNdrId(ndrId);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        ConversationEntity conversation = new ConversationEntity();
        conversation.setNdrEvent(ndr);
        conversation.setState(ConversationState.AWAITING_CUSTOMER);

        String language = ndr.getShipment().getPreferredLanguage();
        conversation.setLanguage(
                language == null || language.isBlank() ? "en" : language
        );
        conversation = conversationRepository.save(conversation);

        saveMessage(
                conversation,
                MessageSender.AI,
                generateInitialMessage(
                        ndr.getShipment().getCustomerName(),
                        conversation.getLanguage()
                )
        );
        return toResponse(conversation);
    }

    public ConversationResponse receiveCustomerMessage(Long conversationId, String text) {
        ConversationEntity conversation =
                conversationMessageService.receiveCustomerMessage(conversationId, text);
        if (conversation.getState() == ConversationState.EXECUTING_ACTION
                && conversation.getPendingAction() != null) {
            actionExecutionService.executeConfirmedAction(
                    conversationId,
                    conversation.getPendingAction()
            );
        }
        return getConversation(conversationId);
    }

    @Transactional
    public ConversationResponse submitCorrectedAddress(
            Long conversationId,
            AddressCorrectionRequest request
    ) {
        ConversationEntity conversation = conversationRepository
                .findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        if (conversation.isHumanTakeover()
                || conversation.getState() != ConversationState.COLLECTING_INFORMATION
                || conversation.getPendingAction() != ProposedAction.UPDATE_ADDRESS) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not collecting a corrected address"
            );
        }
        if (request == null
                || request.line1() == null || request.line1().isBlank()
                || request.city() == null || request.city().isBlank()
                || request.pincode() == null || !request.pincode().matches("\\d{6}")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Corrected address requires line1, city, and a six-digit pincode"
            );
        }

        AddressCorrectionRequest normalized = new AddressCorrectionRequest(
                request.line1().trim(),
                request.landmark() == null ? "" : request.landmark().trim(),
                request.city().trim(),
                request.pincode().trim()
        );
        addressCorrectionActionService.validateServiceablePincode(normalized.pincode());
        confirmationService.proposeAddressCorrection(conversation, normalized);
        saveMessage(
                conversation,
                MessageSender.CUSTOMER,
                "Corrected address details provided."
        );
        saveMessage(
                conversation,
                MessageSender.AI,
                "Please confirm this corrected delivery address: "
                        + normalized.line1()
                        + (normalized.landmark().isBlank()
                                ? ""
                                : ", " + normalized.landmark())
                        + ", " + normalized.city()
                        + " " + normalized.pincode()
                        + ". Reply yes to confirm or no to cancel."
        );
        return toResponse(conversation);
    }

    @Transactional
    public void takeOverConversation(Long conversationId) {
        ConversationEntity conversation = conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        if (conversation.getState() == ConversationState.HUMAN_HANDOFF
                && conversation.isHumanTakeover()) {
            return;
        }
        ConversationState state = conversation.getState();
        if (state == ConversationState.CLOSED
                || state == ConversationState.OPTED_OUT
                || state == ConversationState.ACTION_UNKNOWN
                || state == ConversationState.EXECUTING_ACTION
                || state == ConversationState.HUMAN_HANDOFF) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation cannot be handed over in its current state"
            );
        }
        conversation.setStateBeforeHumanHandoff(
                state == ConversationState.COLLECTING_INFORMATION
                                || state == ConversationState.AWAITING_CONFIRMATION
                        ? ConversationState.AWAITING_CUSTOMER
                        : state
        );
        conversation.setHumanTakeover(true);
        conversation.setState(ConversationState.HUMAN_HANDOFF);
        confirmationService.clearPendingAction(conversation);
        saveMessage(conversation, MessageSender.SYSTEM, "OPS takeover started.");
    }

    @Transactional
    public void resumeConversation(Long conversationId) {
        ConversationEntity conversation = conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        if (!conversation.isHumanTakeover()
                || conversation.getState() != ConversationState.HUMAN_HANDOFF) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not currently under OPS takeover"
            );
        }
        ConversationState resumeState = conversation.getStateBeforeHumanHandoff();
        if (resumeState == null
                || resumeState == ConversationState.CLOSED
                || resumeState == ConversationState.OPTED_OUT
                || resumeState == ConversationState.ACTION_UNKNOWN
                || resumeState == ConversationState.EXECUTING_ACTION
                || resumeState == ConversationState.HUMAN_HANDOFF) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation cannot be resumed to its previous state"
            );
        }
        conversation.setHumanTakeover(false);
        conversation.setState(resumeState);
        conversation.setStateBeforeHumanHandoff(null);
        confirmationService.clearPendingAction(conversation);
        saveMessage(
                conversation,
                MessageSender.SYSTEM,
                "OPS resumed AI handling. Waiting for the customer's next message."
        );
    }

    @Transactional
    public void sendOpsMessage(Long conversationId, String text) {
        ConversationEntity conversation = conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        if (!conversation.isHumanTakeover()
                || conversation.getState() != ConversationState.HUMAN_HANDOFF) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "OPS replies require an active human takeover"
            );
        }
        if (text == null || text.isBlank() || text.length() > 2000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "OPS message must contain between 1 and 2000 characters"
            );
        }
        saveMessage(conversation, MessageSender.OPS, text.trim());
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversation(Long id) {
        return toResponse(getConversationEntity(id));
    }

    @Transactional(readOnly = true)
    public List<ConversationMessageResponse> getMessages(Long id) {
        getConversationEntity(id);
        return messageRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(id)
                .stream()
                .map(this::toMessageResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationActionTimelineResponse getConversationActions(Long id) {
        return actionExecutionService.getConversationActionTimeline(id);
    }

    private ConversationEntity getConversationEntity(Long id) {
        return conversationRepository.findById(id)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
    }

    private MessageEntity saveMessage(
            ConversationEntity conversation,
            MessageSender sender,
            String text
    ) {
        MessageEntity message = new MessageEntity();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setContent(text);
        return messageRepository.save(message);
    }

    private ConversationResponse toResponse(ConversationEntity conversation) {
        List<ConversationMessageResponse> messages = messageRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(conversation.getId())
                .stream()
                .map(this::toMessageResponse)
                .toList();

        return new ConversationResponse(
                conversation.getId(),
                conversation.getNdrEvent().getTmsNdrId(),
                conversation.getNdrEvent().getShipment().getAwb(),
                conversation.getState().name(),
                conversation.getLanguage(),
                messages,
                conversation.getCreatedAt()
        );
    }

    private ConversationMessageResponse toMessageResponse(MessageEntity message) {
        return new ConversationMessageResponse(
                message.getId(),
                message.getSender().name(),
                message.getContent(),
                message.getCreatedAt()
        );
    }

    private String generateInitialMessage(String customerName, String language) {
        String name = customerName == null || customerName.isBlank()
                ? "there"
                : customerName.trim();

        return switch (normalizeLanguage(language)) {
            case "hi" ->
                    "नमस्ते " + name
                            + ", आपके ऑर्डर की डिलीवरी नहीं हो पाई। "
                            + "क्या आप डिलीवरी दोबारा करवाना चाहते हैं?";
            case "ta" ->
                    "வணக்கம் " + name
                            + ", உங்கள் ஆர்டரை வழங்க முடியவில்லை. "
                            + "மீண்டும் டெலிவரி செய்ய வேண்டுமா?";
            case "hinglish" ->
                    "Hi " + name
                            + ", aapke order ki delivery nahi ho paayi. "
                            + "Kya aap dobara delivery chahenge?";
            default ->
                    "Hi " + name
                            + ", we couldn't deliver your order. "
                            + "Would you like us to arrange another delivery?";
        };
    }

    private String normalizeLanguage(String language) {
        if (language == null) {
            return "en";
        }

        return switch (language.trim().toLowerCase(Locale.ROOT)) {
            case "hi", "hindi" -> "hi";
            case "ta", "tamil" -> "ta";
            case "hinglish" -> "hinglish";
            default -> "en";
        };
    }
}
