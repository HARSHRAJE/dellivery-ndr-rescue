package com.dellivery.ndrrescue.customerchat.service;

import com.dellivery.ndrrescue.conversation.dto.ConversationResponse;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.notification.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerChatProvisioningService {

    private final ConversationService conversationService;
    private final ConversationRepository conversationRepository;
    private final CustomerChatLinkService chatLinkService;
    private final NotificationService notificationService;

    public CustomerChatProvisioningService(
            ConversationService conversationService,
            ConversationRepository conversationRepository,
            CustomerChatLinkService chatLinkService,
            NotificationService notificationService
    ) {
        this.conversationService = conversationService;
        this.conversationRepository = conversationRepository;
        this.chatLinkService = chatLinkService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ConversationResponse provisionForNdr(String ndrId) {
        var conversationResponse = conversationService.startConversation(ndrId);
        ensureForConversation(conversationResponse.id());
        return conversationResponse;
    }

    @Transactional
    public void ensureForConversation(Long conversationId) {
        ConversationEntity conversation = conversationRepository
                .findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation not found"
                ));
        provisionLinkIfMissing(conversation);
    }

    private void provisionLinkIfMissing(ConversationEntity conversation) {
        chatLinkService.createIfMissing(conversation)
                .ifPresent(link -> notificationService.enqueueCustomerChatLink(
                        link.entity(),
                        link.chatUrl()
                ));
    }
}
