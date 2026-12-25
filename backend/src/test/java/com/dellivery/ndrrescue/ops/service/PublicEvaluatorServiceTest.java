package com.dellivery.ndrrescue.ops.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.ai.service.ConversationPiiRedactor;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ops.repository.OpsReadRepository;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

class PublicEvaluatorServiceTest {

    @Test
    void evaluatorNdrRecordsUseFixedMasksInsteadOfStoredCustomerValues() {
        OpsReadRepository opsReadRepository = mock(OpsReadRepository.class);
        ConversationRepository conversationRepository =
                mock(ConversationRepository.class);
        MessageRepository messageRepository = mock(MessageRepository.class);
        ActionExecutionRepository actionExecutionRepository =
                mock(ActionExecutionRepository.class);
        var projection = mock(OpsReadRepository.EvaluatorNdrProjection.class);
        when(projection.getNdrId()).thenReturn("ndr-evaluator-test");
        when(projection.getReason()).thenReturn("CUSTOMER_NOT_REACHABLE");
        when(projection.getAttemptNo()).thenReturn(2);
        when(projection.getStatus()).thenReturn("OPEN");
        when(opsReadRepository.findEvaluatorNdrs(any(Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(
                        List.of(projection)
                ));

        var service = new PublicEvaluatorService(
                opsReadRepository,
                conversationRepository,
                messageRepository,
                actionExecutionRepository,
                new ConversationPiiRedactor()
        );

        var response = service.listNdrs(0, 20).content().getFirst();

        assertEquals("Customer (masked)", response.customerNameMasked());
        assertEquals("**********", response.phoneNumberMasked());
        assertEquals("ndr-evaluator-test", response.ndrId());
    }

    @Test
    void evaluatorConversationRedactsPiiAndOmitsInternalSystemMessages() {
        OpsReadRepository opsReadRepository = mock(OpsReadRepository.class);
        ConversationRepository conversationRepository =
                mock(ConversationRepository.class);
        MessageRepository messageRepository = mock(MessageRepository.class);
        ActionExecutionRepository actionExecutionRepository =
                mock(ActionExecutionRepository.class);

        ShipmentEntity shipment = new ShipmentEntity();
        shipment.setAwb("PRIVATE-AWB-001");
        shipment.setCustomerName("Private Evaluator Name");
        shipment.setCustomerPhone("9876543210");
        shipment.setAddressLine1("12 Example Street");
        shipment.setCity("Pune");
        shipment.setPincode("411001");

        NdrEventEntity ndrEvent = new NdrEventEntity();
        ndrEvent.setTmsNdrId("ndr-evaluator-test");
        ndrEvent.setShipment(shipment);

        ConversationEntity conversation = new ConversationEntity();
        conversation.setNdrEvent(ndrEvent);
        conversation.setState(ConversationState.AWAITING_CUSTOMER);
        conversation.setLanguage("en");
        when(conversationRepository.findByNdrEvent_TmsNdrId("ndr-evaluator-test"))
                .thenReturn(Optional.of(conversation));

        MessageEntity customerMessage = message(
                MessageSender.CUSTOMER,
                "Hi Private Evaluator Name, call me at 9876543210 about PRIVATE-AWB-001"
        );
        MessageEntity addressMessage = message(
                MessageSender.AI,
                "Please deliver to 12 Example Street, Pune 411001"
        );
        MessageEntity systemMessage = message(
                MessageSender.SYSTEM,
                "Private internal note for Private Evaluator Name"
        );
        when(messageRepository
                .findByConversation_IdOrderByCreatedAtDescIdDesc(
                        nullable(Long.class),
                        any(Pageable.class)
                ))
                .thenReturn(List.of(systemMessage, addressMessage, customerMessage));
        when(actionExecutionRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(nullable(Long.class)))
                .thenReturn(List.of());

        var service = new PublicEvaluatorService(
                opsReadRepository,
                conversationRepository,
                messageRepository,
                actionExecutionRepository,
                new ConversationPiiRedactor()
        );

        var response = service.getConversation("ndr-evaluator-test");

        assertEquals(2, response.messages().size());
        String text = response.messages().toString();
        assertFalse(text.contains("Private Evaluator Name"));
        assertFalse(text.contains("9876543210"));
        assertFalse(text.contains("PRIVATE-AWB-001"));
        assertFalse(text.contains("Example Street"));
        assertFalse(text.contains("Pune"));
        assertFalse(text.contains("411001"));
        assertFalse(text.contains("Private internal note"));
    }

    private MessageEntity message(MessageSender sender, String content) {
        MessageEntity message = new MessageEntity();
        message.setSender(sender);
        message.setContent(content);
        return message;
    }
}
