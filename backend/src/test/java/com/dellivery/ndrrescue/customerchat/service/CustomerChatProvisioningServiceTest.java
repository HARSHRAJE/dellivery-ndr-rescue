package com.dellivery.ndrrescue.customerchat.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.customerchat.entity.CustomerChatLinkEntity;
import com.dellivery.ndrrescue.notification.service.NotificationService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CustomerChatProvisioningServiceTest {

    @Test
    void ensuresExistingConversationsReceiveLinksAndNotificationOutboxEntries() {
        ConversationService conversationService = mock(ConversationService.class);
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        CustomerChatLinkService linkService = mock(CustomerChatLinkService.class);
        NotificationService notificationService = mock(NotificationService.class);
        ConversationEntity conversation = mock(ConversationEntity.class);
        CustomerChatLinkEntity link = mock(CustomerChatLinkEntity.class);
        var createdLink = new CustomerChatLinkService.CreatedCustomerChatLink(
                link,
                "opaque-token",
                "https://frontend.example/chat/opaque-token"
        );
        when(conversationRepository.findById(42L)).thenReturn(Optional.of(conversation));
        when(linkService.createIfMissing(conversation)).thenReturn(Optional.of(createdLink));

        CustomerChatProvisioningService service = new CustomerChatProvisioningService(
                conversationService,
                conversationRepository,
                linkService,
                notificationService
        );

        service.ensureForConversation(42L);

        verify(notificationService).enqueueCustomerChatLink(
                link,
                "https://frontend.example/chat/opaque-token"
        );
    }
}
