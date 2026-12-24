package com.dellivery.ndrrescue.customerchat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.customerchat.entity.CustomerChatLinkEntity;
import com.dellivery.ndrrescue.customerchat.repository.CustomerChatLinkRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CustomerChatLinkServiceTest {

    @Test
    void createsUrlSafeTokenAndPersistsOnlyItsHash() {
        CustomerChatLinkRepository repository = mock(CustomerChatLinkRepository.class);
        ConversationEntity conversation = mock(ConversationEntity.class);
        when(conversation.getId()).thenReturn(51L);
        when(repository.findByConversation_Id(51L)).thenReturn(Optional.empty());
        when(repository.save(any(CustomerChatLinkEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CustomerChatLinkService service =
                new CustomerChatLinkService(repository, "https://frontend.example/");

        var created = service.createIfMissing(conversation).orElseThrow();
        ArgumentCaptor<CustomerChatLinkEntity> linkCaptor =
                ArgumentCaptor.forClass(CustomerChatLinkEntity.class);
        verify(repository).save(linkCaptor.capture());
        CustomerChatLinkEntity saved = linkCaptor.getValue();

        assertTrue(created.token().matches("[A-Za-z0-9_-]{43}"));
        assertEquals(
                "https://frontend.example/chat/" + created.token(),
                created.chatUrl()
        );
        assertEquals(
                CustomerChatLinkService.hashToken(created.token()),
                saved.getTokenHash()
        );
        assertNotEquals(created.token(), saved.getTokenHash());
        assertTrue(saved.getExpiresAt().isAfter(Instant.now()));
        assertFalse(saved.isRevoked());
    }

    @Test
    void doesNotCreateAnotherLinkForAnExistingConversation() {
        CustomerChatLinkRepository repository = mock(CustomerChatLinkRepository.class);
        ConversationEntity conversation = mock(ConversationEntity.class);
        when(conversation.getId()).thenReturn(52L);
        when(repository.findByConversation_Id(52L))
                .thenReturn(Optional.of(new CustomerChatLinkEntity()));

        CustomerChatLinkService service =
                new CustomerChatLinkService(repository, "http://localhost:3000");

        assertTrue(service.createIfMissing(conversation).isEmpty());
    }
}
