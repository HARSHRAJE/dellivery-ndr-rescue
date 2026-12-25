package com.dellivery.ndrrescue.customerchat.service;

import com.dellivery.ndrrescue.agent.language.CustomerLanguage;
import com.dellivery.ndrrescue.conversation.dto.ConversationMessageResponse;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.customerchat.dto.CustomerChatMessageResponse;
import com.dellivery.ndrrescue.customerchat.dto.CustomerChatResponse;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerChatService {

    private static final Set<String> CUSTOMER_VISIBLE_SENDERS =
            Set.of("CUSTOMER", "AI", "OPS");

    private final CustomerChatLinkService chatLinkService;
    private final ConversationService conversationService;

    public CustomerChatService(
            CustomerChatLinkService chatLinkService,
            ConversationService conversationService
    ) {
        this.chatLinkService = chatLinkService;
        this.conversationService = conversationService;
    }

    @Transactional(readOnly = true)
    public CustomerChatResponse getChat(String token) {
        var link = chatLinkService.requireValidToken(token);
        var conversation = link.getConversation();
        var shipment = conversation.getNdrEvent().getShipment();
        return new CustomerChatResponse(
                shipment.getCustomerName(),
                shipment.getAwb(),
                conversation.getState().name(),
                CustomerLanguage.fromCode(conversation.getLanguage()).getCode(),
                visibleMessages(conversation.getId())
        );
    }

    @Transactional(readOnly = true)
    public List<CustomerChatMessageResponse> getMessages(String token) {
        var link = chatLinkService.requireValidToken(token);
        return visibleMessages(link.getConversation().getId());
    }

    @Transactional
    public CustomerChatResponse sendMessage(
            String token,
            String message,
            String preferredLanguage
    ) {
        var link = chatLinkService.requireValidToken(token);
        conversationService.receiveCustomerChatMessage(
                link.getConversation().getId(),
                message.trim(),
                preferredLanguage
        );
        return getChat(token);
    }

    private List<CustomerChatMessageResponse> visibleMessages(Long conversationId) {
        return conversationService.getMessages(conversationId).stream()
                .filter(this::isCustomerVisible)
                .map(message -> new CustomerChatMessageResponse(
                        message.sender(),
                        message.text(),
                        message.createdAt()
                ))
                .toList();
    }

    private boolean isCustomerVisible(ConversationMessageResponse message) {
        return CUSTOMER_VISIBLE_SENDERS.contains(message.sender());
    }
}
