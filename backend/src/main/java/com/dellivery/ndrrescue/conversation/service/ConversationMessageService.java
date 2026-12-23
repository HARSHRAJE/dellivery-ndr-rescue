package com.dellivery.ndrrescue.conversation.service;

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

    public ConversationMessageService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            AiConversationService aiConversationService
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.aiConversationService = aiConversationService;
    }

    @Transactional
    public ConversationEntity receiveCustomerMessage(Long conversationId, String text) {
        ConversationEntity conversation = conversationRepository
                .findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        ensureAcceptingMessages(conversation);

        MessageEntity customerMessage = new MessageEntity();
        customerMessage.setConversation(conversation);
        customerMessage.setSender(MessageSender.CUSTOMER);
        customerMessage.setContent(text);
        customerMessage = messageRepository.save(customerMessage);

        return aiConversationService.processCustomerMessage(
                conversationId,
                customerMessage.getId(),
                text
        );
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
