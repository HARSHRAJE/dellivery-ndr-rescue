package com.dellivery.ndrrescue.conversation.service;

import com.dellivery.ndrrescue.agent.language.CustomerLanguage;
import com.dellivery.ndrrescue.agent.language.CustomerLanguageDetector;
import com.dellivery.ndrrescue.ai.service.AiConversationService;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ConversationMessageService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final AiConversationService aiConversationService;
    private final CustomerLanguageDetector languageDetector;

    public ConversationMessageService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            AiConversationService aiConversationService,
            CustomerLanguageDetector languageDetector
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.aiConversationService = aiConversationService;
        this.languageDetector = languageDetector;
    }

    @Transactional
    public ConversationEntity receiveCustomerMessage(Long conversationId, String text) {
        return receiveCustomerMessage(conversationId, text, null, false);
    }

    @Transactional
    public ConversationEntity receiveCustomerMessage(
            Long conversationId,
            String text,
            String explicitLanguage
    ) {
        return receiveCustomerMessage(conversationId, text, explicitLanguage, false);
    }

    @Transactional
    public ConversationEntity receiveCustomerChatMessage(
            Long conversationId,
            String text,
            String explicitLanguage
    ) {
        return receiveCustomerMessage(conversationId, text, explicitLanguage, true);
    }

    private ConversationEntity receiveCustomerMessage(
            Long conversationId,
            String text,
            String explicitLanguage,
            boolean allowHumanTakeover
    ) {
        ConversationEntity conversation = conversationRepository
                .findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        ensureAcceptingMessages(conversation, allowHumanTakeover);
        String shipmentLanguage = conversation.getNdrEvent()
                .getShipment()
                .getPreferredLanguage();
        CustomerLanguage selectedLanguage = languageDetector.resolve(
                text,
                explicitLanguage,
                conversation.getLanguage(),
                shipmentLanguage
        );
        conversation.setLanguage(selectedLanguage.getCode());

        MessageEntity customerMessage = new MessageEntity();
        customerMessage.setConversation(conversation);
        customerMessage.setSender(MessageSender.CUSTOMER);
        customerMessage.setContent(text);
        customerMessage = messageRepository.save(customerMessage);

        if (allowHumanTakeover
                && conversation.getState() == ConversationState.HUMAN_HANDOFF
                && conversation.isHumanTakeover()) {
            return conversation;
        }

        return aiConversationService.processCustomerMessage(
                conversationId,
                customerMessage.getId(),
                text
        );
    }

    private void ensureAcceptingMessages(
            ConversationEntity conversation,
            boolean allowHumanTakeover
    ) {
        boolean activeHumanTakeover = allowHumanTakeover
                && conversation.getState() == ConversationState.HUMAN_HANDOFF
                && conversation.isHumanTakeover();
        if (conversation.getState() == ConversationState.CLOSED
                || conversation.getState() == ConversationState.RESOLVED
                || conversation.getState() == ConversationState.OPTED_OUT
                || (conversation.getState() == ConversationState.HUMAN_HANDOFF
                        && !activeHumanTakeover)
                || conversation.getState() == ConversationState.ACTION_UNKNOWN
                || conversation.getState() == ConversationState.EXECUTING_ACTION
                || (conversation.isHumanTakeover() && !activeHumanTakeover)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not accepting customer messages"
            );
        }
    }
}
