package com.dellivery.ndrrescue.ai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.ai.client.LlmClient;
import com.dellivery.ndrrescue.ai.client.LlmProviderException;
import com.dellivery.ndrrescue.ai.client.MockLlmClient;
import com.dellivery.ndrrescue.agent.language.LanguageScriptValidator;
import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.action.service.ReattemptScheduleParser;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConfirmationService;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import com.dellivery.ndrrescue.serviceability.service.ServiceabilityService;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import tools.jackson.databind.ObjectMapper;

class AiConversationServiceTest {

    @Test
    void mapsLifecycleIntentsAndConfirmationToExpectedStates() {
        Fixture retry = fixture(ConversationState.AWAITING_CUSTOMER, null);
        String scheduleRequest = validScheduleRequest();
        retry.service().processCustomerMessage(1L, 42L, scheduleRequest);
        ArgumentCaptor<ConversationContext> retryContext =
                ArgumentCaptor.forClass(ConversationContext.class);
        ArgumentCaptor<String> retryMessage = ArgumentCaptor.forClass(String.class);
        verify(retry.llmClient()).generateDecision(
                retryContext.capture(),
                retryMessage.capture()
        );
        assertEquals(
                ConversationState.AWAITING_CUSTOMER.name(),
                retryContext.getValue().conversationState()
        );
        assertEquals("CUSTOMER_NOT_REACHABLE", retryContext.getValue().ndrReason());
        assertEquals("No response from recipient", retryContext.getValue().courierRemark());
        assertEquals(1, retryContext.getValue().attemptNo());
        assertEquals("COD", retryContext.getValue().paymentMode());
        assertEquals("en", retryContext.getValue().preferredLanguage());
        assertEquals(scheduleRequest, retryMessage.getValue());
        assertEquals(ConversationState.AWAITING_CONFIRMATION, retry.conversation().getState());
        assertEquals(ProposedAction.REATTEMPT, retry.conversation().getPendingAction());
        assertTrue(retry.conversation().getPendingActionDetails().contains("\"slot\":\"morning\""));

        Fixture address = fixture(ConversationState.AWAITING_CUSTOMER, null);
        address.service().processCustomerMessage(1L, 42L, "My address is wrong");
        assertEquals(ConversationState.COLLECTING_INFORMATION, address.conversation().getState());
        assertEquals(ProposedAction.UPDATE_ADDRESS, address.conversation().getPendingAction());

        Fixture prepaid = fixture(ConversationState.AWAITING_CUSTOMER, null);
        prepaid.service().processCustomerMessage(1L, 42L, "I want to pay online");
        assertEquals(ConversationState.AWAITING_CONFIRMATION, prepaid.conversation().getState());
        assertEquals(ProposedAction.SWITCH_PAYMENT_MODE, prepaid.conversation().getPendingAction());

        Fixture rto = fixture(ConversationState.AWAITING_CUSTOMER, null);
        rto.service().processCustomerMessage(1L, 42L, "Return my parcel");
        assertEquals(ConversationState.AWAITING_CONFIRMATION, rto.conversation().getState());
        assertEquals(ProposedAction.RTO, rto.conversation().getPendingAction());

        Fixture confirmation = fixture(
                ConversationState.AWAITING_CONFIRMATION,
                ProposedAction.REATTEMPT
        );
        ConversationEntity updated = confirmation.service()
                .processCustomerMessage(1L, 42L, "Yes, please");
        assertEquals(ConversationState.EXECUTING_ACTION, updated.getState());
        assertEquals(ProposedAction.REATTEMPT, updated.getPendingAction());
        verify(confirmation.messageRepository()).save(any(MessageEntity.class));
        verify(confirmation.llmClient(), never()).generateDecision(any(), anyString());
    }

    @Test
    void asksForDateAndSlotInsteadOfCreatingAnUnexecutablePendingAction() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);

        fixture.service().processCustomerMessage(1L, 42L, "Please deliver tomorrow");

        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        assertNull(fixture.conversation().getPendingAction());
        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository()).save(savedMessage.capture());
        assertTrue(savedMessage.getValue().getContent().contains("morning, afternoon, or evening"));
    }

    @Test
    void escalatesRedeliveryRequestsWhenServiceabilityIsUnknown() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        when(fixture.serviceabilityService().checkForDelivery(
                "411001",
                ServiceabilityService.DEMO_CARRIER
        )).thenReturn(new ServiceabilityResponse(
                "411001",
                ServiceabilityService.DEMO_CARRIER,
                ServiceabilityStatus.UNKNOWN,
                false,
                false,
                "NO_DATA",
                null
        ));

        fixture.service().processCustomerMessage(
                1L,
                42L,
                validScheduleRequest()
        );

        assertEquals(ConversationState.HUMAN_HANDOFF, fixture.conversation().getState());
        assertTrue(fixture.conversation().isHumanTakeover());
        assertNull(fixture.conversation().getPendingAction());
        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository()).save(savedMessage.capture());
        assertTrue(savedMessage.getValue().getContent().contains(
                "I'll ask our operations team to verify it"
        ));
    }

    @Test
    void rechecksServiceabilityBeforeAcceptingAReattemptConfirmation() {
        Fixture fixture = fixture(
                ConversationState.AWAITING_CONFIRMATION,
                ProposedAction.REATTEMPT
        );
        when(fixture.serviceabilityService().checkForDelivery(
                "411001",
                ServiceabilityService.DEMO_CARRIER
        )).thenReturn(new ServiceabilityResponse(
                "411001",
                ServiceabilityService.DEMO_CARRIER,
                ServiceabilityStatus.NOT_SERVICEABLE,
                false,
                false,
                "OPS_MANAGED",
                null
        ));

        fixture.service().processCustomerMessage(1L, 42L, "Yes, please");

        assertEquals(ConversationState.HUMAN_HANDOFF, fixture.conversation().getState());
        assertTrue(fixture.conversation().isHumanTakeover());
        assertNull(fixture.conversation().getPendingAction());
        verify(fixture.llmClient(), never()).generateDecision(any(), anyString());
    }

    @Test
    void closesOrOptsOutAndDoesNotCallLlmAfterOpsTakeover() {
        Fixture optOut = fixture(ConversationState.AWAITING_CUSTOMER, null);
        optOut.service().processCustomerMessage(1L, 42L, "STOP");
        assertEquals(ConversationState.OPTED_OUT, optOut.conversation().getState());
        assertNull(optOut.conversation().getPendingAction());
        assertNull(optOut.conversation().getPendingActionDetails());
        verify(optOut.llmClient(), never()).generateDecision(any(), anyString());

        Fixture refusal = fixture(ConversationState.AWAITING_CUSTOMER, null);
        refusal.service().processCustomerMessage(1L, 42L, "No, I don't want it");
        assertEquals(ConversationState.CLOSED, refusal.conversation().getState());

        Fixture abusive = fixture(ConversationState.AWAITING_CUSTOMER, null);
        abusive.service().processCustomerMessage(1L, 42L, "You are stupid");
        assertEquals(ConversationState.CLOSED, abusive.conversation().getState());

        Fixture takeover = fixture(ConversationState.AWAITING_CUSTOMER, null);
        takeover.conversation().setHumanTakeover(true);
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> takeover.service().processCustomerMessage(1L, 42L, "Hello")
        );
        verify(takeover.llmClient(), never()).generateDecision(any(), anyString());
    }

    @Test
    void doesNotCallLlmWhileAnActionIsExecutingOrUnresolved() {
        Fixture executing = fixture(ConversationState.EXECUTING_ACTION, ProposedAction.RTO);
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> executing.service().processCustomerMessage(1L, 42L, "Yes")
        );
        verify(executing.llmClient(), never()).generateDecision(any(), anyString());

        Fixture unresolved = fixture(ConversationState.ACTION_UNKNOWN, ProposedAction.RTO);
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> unresolved.service().processCustomerMessage(1L, 42L, "Yes")
        );
        verify(unresolved.llmClient(), never()).generateDecision(any(), anyString());
    }

    @Test
    void asksForClarificationOnBareYesWithoutPendingAction() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);

        fixture.service().processCustomerMessage(1L, 42L, "YES");

        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        assertNull(fixture.conversation().getPendingAction());
        verify(fixture.llmClient(), never()).generateDecision(any(), anyString());
    }

    @Test
    void cancelsPendingActionOnActuallyNo() {
        Fixture fixture = fixture(
                ConversationState.AWAITING_CONFIRMATION,
                ProposedAction.REATTEMPT
        );

        fixture.service().processCustomerMessage(1L, 42L, "Actually, no");

        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        assertNull(fixture.conversation().getPendingAction());
        assertNull(fixture.conversation().getPendingActionDetails());
        verify(fixture.llmClient(), never()).generateDecision(any(), anyString());
    }

    @Test
    void confirmationMustMatchStoredActionAndDetails() {
        ConfirmationService confirmationService =
                new ConfirmationService(new ObjectMapper());
        ConversationEntity conversation = new ConversationEntity();
        conversation.setState(ConversationState.AWAITING_CONFIRMATION);
        conversation.setPendingAction(ProposedAction.REATTEMPT);
        conversation.setPendingActionDetails(
                "{\"action\":\"REATTEMPT\",\"request\":\"Please deliver tomorrow\"}"
        );

        assertThrows(
                IllegalStateException.class,
                () -> confirmationService.confirm(
                        conversation,
                        ProposedAction.RTO,
                        conversation.getPendingActionDetails()
                )
        );
        assertThrows(
                IllegalStateException.class,
                () -> confirmationService.confirm(
                        conversation,
                        ProposedAction.REATTEMPT,
                        "{\"action\":\"REATTEMPT\",\"request\":\"Please deliver Friday\"}"
                )
        );
        confirmationService.confirm(
                conversation,
                ProposedAction.REATTEMPT,
                conversation.getPendingActionDetails()
        );
        assertEquals(ConversationState.EXECUTING_ACTION, conversation.getState());
    }

    @Test
    void persistsSafeFallbackWhenGroqIsUnavailableWithoutChangingState() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        doThrow(new LlmProviderException("Groq unavailable"))
                .when(fixture.llmClient())
                .generateDecision(any(), anyString());

        fixture.service().processCustomerMessage(1L, 42L, "Please help with my delivery.");

        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        assertNull(fixture.conversation().getPendingAction());
        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository()).save(savedMessage.capture());
        assertTrue(savedMessage.getValue().getContent().contains("temporarily unavailable"));
    }

    @Test
    void answersLiveStatusQuestionsWithoutAskingTheLlmToInventAStatus() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);

        fixture.service().processCustomerMessage(1L, 42L, "Where is my parcel?");

        verify(fixture.llmClient(), never()).generateDecision(any(), anyString());
        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository()).save(savedMessage.capture());
        assertTrue(savedMessage.getValue().getContent().contains("can't confirm"));
        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());

        Fixture hindi = fixture(ConversationState.AWAITING_CUSTOMER, null);
        hindi.conversation().setLanguage("hi");
        hindi.service().processCustomerMessage(1L, 42L, "मेरा पार्सल कहाँ है?");

        verify(hindi.llmClient(), never()).generateDecision(any(), anyString());
        ArgumentCaptor<MessageEntity> hindiReply =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(hindi.messageRepository()).save(hindiReply.capture());
        assertTrue(hindiReply.getValue().getContent().contains("लाइव ट्रैकिंग"));
    }

    @Test
    void redactsPiiFromCurrentMessageAndPriorContext() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        fixture.shipment().setCustomerName("Rahul");
        fixture.shipment().setAddressLine1("SECRET_ADDRESS");
        fixture.conversation().getNdrEvent().setCourierRemark(
                "Recipient unavailable at 12 Main St, Delhi, phone 9876543210"
        );

        MessageEntity priorMessage = new MessageEntity();
        priorMessage.setSender(MessageSender.CUSTOMER);
        priorMessage.setContent(
                "My address is 19 Green Lane, Chennai. Call Rahul at 9876543210."
        );
        when(fixture.messageRepository().findByConversation_IdOrderByCreatedAtDescIdDesc(
                1L,
                PageRequest.of(0, 21)
        ))
                .thenReturn(List.of(priorMessage));
        doReturn(new ConversationDecision(
                        "Could you clarify your delivery request?",
                        CustomerIntent.OTHER,
                        ProposedAction.NONE,
                        false,
                        false,
                        "en",
                        0.9
                ))
                .when(fixture.llmClient())
                .generateDecision(any(), anyString());

        fixture.service().processCustomerMessage(
                1L,
                42L,
                "Please call 9876543210"
        );

        ArgumentCaptor<ConversationContext> contextCaptor =
                ArgumentCaptor.forClass(ConversationContext.class);
        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        verify(fixture.llmClient()).generateDecision(
                contextCaptor.capture(),
                messageCaptor.capture()
        );
        assertFalse(contextCaptor.getValue().toString().contains("Rahul"));
        assertFalse(contextCaptor.getValue().toString().contains("SECRET_ADDRESS"));
        assertFalse(contextCaptor.getValue().toString().contains("9876543210"));
        assertTrue(contextCaptor.getValue().courierRemark().contains("address details withheld"));
        assertTrue(contextCaptor.getValue().history().get(0).text()
                .contains("address details withheld"));
        assertFalse(messageCaptor.getValue().contains("9876543210"));
        assertFalse(new ConversationPiiRedactor()
                .redact("12 Main St, Delhi", false)
                .contains("12 Main St"));
    }

    @Test
    void boundsModelHistoryByRecentMessagesAndCharacterBudget() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        fixture.conversation().getNdrEvent().setCourierRemark("remark ".repeat(1_000));
        List<MessageEntity> latestMessages = new ArrayList<>();
        for (int index = 24; index >= 5; index--) {
            MessageEntity message = new MessageEntity();
            message.setSender(MessageSender.AI);
            message.setContent("history-" + index + " " + "x".repeat(900));
            latestMessages.add(message);
        }
        when(fixture.messageRepository().findByConversation_IdOrderByCreatedAtDescIdDesc(
                1L,
                PageRequest.of(0, 21)
        )).thenReturn(latestMessages);

        fixture.service().processCustomerMessage(1L, 42L, "Hello");

        ArgumentCaptor<ConversationContext> contextCaptor =
                ArgumentCaptor.forClass(ConversationContext.class);
        verify(fixture.llmClient()).generateDecision(
                contextCaptor.capture(),
                anyString()
        );
        List<ConversationContext.ConversationHistoryMessage> contextHistory =
                contextCaptor.getValue().history();
        int historyCharacters = contextHistory.stream()
                .mapToInt(message -> message.sender().length() + 2 + message.text().length())
                .sum();

        assertTrue(contextHistory.size() <= 20);
        assertTrue(historyCharacters <= 12_000);
        assertTrue(contextCaptor.getValue().courierRemark().length() <= 2_000);
        assertTrue(contextHistory.get(0).text().startsWith("history-"));
        assertTrue(contextHistory.get(contextHistory.size() - 1).text()
                .startsWith("history-24"));
    }

    @Test
    void fallsBackWhenLlmDecisionWouldBypassActionConfirmation() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        doReturn(new ConversationDecision(
                        "I will change the payment mode.",
                        CustomerIntent.SWITCH_TO_PREPAID,
                        ProposedAction.SWITCH_PAYMENT_MODE,
                        false,
                        false,
                        "en",
                        0.99
                ))
                .when(fixture.llmClient())
                .generateDecision(any(), anyString());

        fixture.service().processCustomerMessage(1L, 42L, "Pay online");

        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        assertNull(fixture.conversation().getPendingAction());
        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository()).save(savedMessage.capture());
        assertTrue(savedMessage.getValue().getContent().contains("temporarily unavailable"));
    }

    @Test
    void fallsBackWhenLlmInventsDeliveryStatus() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        doReturn(new ConversationDecision(
                        "Your parcel is out for delivery.",
                        CustomerIntent.OTHER,
                        ProposedAction.NONE,
                        false,
                        false,
                        "en",
                        0.99
                ))
                .when(fixture.llmClient())
                .generateDecision(any(), anyString());

        fixture.service().processCustomerMessage(1L, 42L, "I want to pay online");

        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository()).save(savedMessage.capture());
        assertFalse(savedMessage.getValue().getContent().contains("out for delivery"));
        assertTrue(savedMessage.getValue().getContent().contains("temporarily unavailable"));
    }

    @Test
    void replacesLowConfidenceDecisionsWithClarification() {
        ConversationDecisionValidator validator = decisionValidator();
        ConversationContext context = new ConversationContext(
                "CUSTOMER_NOT_REACHABLE",
                null,
                1,
                "COD",
                "en",
                ConversationState.AWAITING_CUSTOMER.name(),
                null,
                null,
                List.of()
        );

        ConversationDecision safe = validator.validate(
                new ConversationDecision(
                        "Schedule a new delivery.",
                        CustomerIntent.REQUEST_NEW_SLOT,
                        ProposedAction.REATTEMPT,
                        true,
                        false,
                        "en",
                        0.3
                ),
                context,
                "I am not sure"
        );

        assertEquals(CustomerIntent.OTHER, safe.intent());
        assertEquals(ProposedAction.NONE, safe.proposedAction());
        assertFalse(safe.requiresConfirmation());
        assertTrue(safe.reply().contains("clarify"));
    }

    @Test
    void rejectsCompensationPromisesAndUnverifiedActionSuccessClaims() {
        ConversationDecisionValidator validator = decisionValidator();
        ConversationContext context = new ConversationContext(
                "CUSTOMER_NOT_REACHABLE",
                null,
                1,
                "COD",
                "en",
                ConversationState.AWAITING_CUSTOMER.name(),
                null,
                null,
                List.of()
        );

        assertThrows(
                IllegalStateException.class,
                () -> validator.validate(
                        new ConversationDecision(
                                "We will issue a refund.",
                                CustomerIntent.OTHER,
                                ProposedAction.NONE,
                                false,
                                false,
                                "en",
                                0.9
                        ),
                        context,
                        "Where is my parcel?"
                )
        );
        assertThrows(
                IllegalStateException.class,
                () -> validator.validate(
                        new ConversationDecision(
                                "Your delivery has been scheduled.",
                                CustomerIntent.REQUEST_NEW_SLOT,
                                ProposedAction.REATTEMPT,
                                true,
                                false,
                                "en",
                                0.9
                        ),
                        context,
                        "Please deliver tomorrow"
                )
        );
    }

    @Test
    void retriesWrongScriptAndUsesLocalizedFallbackWithoutExecutingAction() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        fixture.conversation().setLanguage("hi");
        ConversationDecision invalid = new ConversationDecision(
                "Sure, we can try again tomorrow.",
                CustomerIntent.REQUEST_NEW_SLOT,
                ProposedAction.REATTEMPT,
                true,
                false,
                "en",
                0.9
        );
        doReturn(invalid)
                .when(fixture.llmClient())
                .generateDecision(any(), anyString());
        doReturn(invalid)
                .when(fixture.llmClient())
                .generateDecision(any(), anyString(), anyString());

        fixture.service().processCustomerMessage(
                1L,
                42L,
                validScheduleRequest()
        );

        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository())
                .save(savedMessage.capture());
        assertTrue(savedMessage.getValue().getContent().contains("माफ़ कीजिए"));
        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
        assertNull(fixture.conversation().getPendingAction());
    }

    @Test
    void retriesWrongScriptOnceAndAcceptsAValidLocalizedDecision() {
        Fixture fixture = fixture(ConversationState.AWAITING_CUSTOMER, null);
        fixture.conversation().setLanguage("ta");
        ConversationDecision invalid = new ConversationDecision(
                "Please tell me a delivery date and time.",
                CustomerIntent.OTHER,
                ProposedAction.NONE,
                false,
                false,
                "en",
                0.8
        );
        ConversationDecision localized = new ConversationDecision(
                "டெலிவரி தேதியையும் நேரத்தையும் தெரிவிக்கவும்.",
                CustomerIntent.OTHER,
                ProposedAction.NONE,
                false,
                false,
                "ta",
                0.8
        );
        doReturn(invalid)
                .when(fixture.llmClient())
                .generateDecision(any(), anyString());
        doReturn(localized)
                .when(fixture.llmClient())
                .generateDecision(any(), anyString(), anyString());

        fixture.service().processCustomerMessage(
                1L,
                42L,
                "What can I do?"
        );

        ArgumentCaptor<MessageEntity> savedMessage =
                ArgumentCaptor.forClass(MessageEntity.class);
        verify(fixture.messageRepository())
                .save(savedMessage.capture());
        assertEquals(
                localized.reply(),
                savedMessage.getValue().getContent()
        );
        assertEquals(ConversationState.AWAITING_CUSTOMER, fixture.conversation().getState());
    }

    @Test
    void doesNotAllowPaymentSwitchForAnAlreadyPrepaidShipment() {
        ConversationDecisionValidator validator = decisionValidator();
        ConversationContext context = new ConversationContext(
                "CUSTOMER_NOT_REACHABLE",
                null,
                1,
                "PREPAID",
                "en",
                ConversationState.AWAITING_CUSTOMER.name(),
                null,
                null,
                List.of()
        );

        ConversationDecision safe = validator.validate(
                new ConversationDecision(
                        "Would you like to change this order to prepaid? Please confirm.",
                        CustomerIntent.SWITCH_TO_PREPAID,
                        ProposedAction.SWITCH_PAYMENT_MODE,
                        true,
                        false,
                        "en",
                        0.95
                ),
                context,
                "Pay online"
        );

        assertEquals(CustomerIntent.OTHER, safe.intent());
        assertEquals(ProposedAction.NONE, safe.proposedAction());
        assertFalse(safe.requiresConfirmation());
    }

    @Test
    void requiresAnExplicitAffirmativeMessageBeforeAcceptingConfirmation() {
        ConversationDecisionValidator validator = decisionValidator();
        ConversationContext context = new ConversationContext(
                "CUSTOMER_NOT_REACHABLE",
                null,
                1,
                "COD",
                "en",
                ConversationState.AWAITING_CONFIRMATION.name(),
                ProposedAction.REATTEMPT,
                "{\"action\":\"REATTEMPT\",\"request\":\"Please deliver tomorrow\"}",
                List.of()
        );
        ConversationDecision confirmation = new ConversationDecision(
                "Thanks, confirmation noted.",
                CustomerIntent.CONFIRM_REATTEMPT,
                ProposedAction.REATTEMPT,
                false,
                false,
                "en",
                0.9
        );

        assertThrows(
                IllegalStateException.class,
                () -> validator.validate(confirmation, context, "Where is my parcel?")
        );
        assertEquals(
                confirmation,
                validator.validate(confirmation, context, "Yes, please")
        );
    }

    private Fixture fixture(ConversationState state, ProposedAction pendingAction) {
        ConversationRepository conversationRepository =
                mock(ConversationRepository.class);
        MessageRepository messageRepository = mock(MessageRepository.class);
        LlmClient llmClient = mock(LlmClient.class);
        ConversationEntity conversation = new ConversationEntity();
        conversation.setState(state);
        conversation.setLanguage("en");
        conversation.setPendingAction(pendingAction);
        if (pendingAction != null) {
            conversation.setPendingActionDetails(
                    "{\"action\":\"" + pendingAction.name()
                            + "\",\"request\":\"Please deliver tomorrow\"}"
            );
        }
        NdrEventEntity ndrEvent = new NdrEventEntity();
        ndrEvent.setReasonCode("CUSTOMER_NOT_REACHABLE");
        ndrEvent.setCourierRemark("No response from recipient");
        ndrEvent.setAttemptNo(1);
        ShipmentEntity shipment = new ShipmentEntity();
        shipment.setAwb("awb-1");
        shipment.setPincode("411001");
        shipment.setPaymentMode("COD");
        shipment.setCustomerName("Test Customer");
        ndrEvent.setShipment(shipment);
        conversation.setNdrEvent(ndrEvent);

        when(conversationRepository.findById(1L)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversation_IdOrderByCreatedAtDescIdDesc(
                1L,
                PageRequest.of(0, 21)
        ))
                .thenReturn(List.of());
        when(messageRepository.save(any(MessageEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> new MockLlmClient().generateDecision(
                        invocation.getArgument(0),
                        invocation.getArgument(1)
                ))
                .when(llmClient)
                .generateDecision(any(), anyString());
        doAnswer(invocation -> new MockLlmClient().generateDecision(
                        invocation.getArgument(0),
                        invocation.getArgument(1),
                        invocation.getArgument(2)
                ))
                .when(llmClient)
                .generateDecision(any(), anyString(), anyString());

        ConfirmationService confirmationService =
                new ConfirmationService(new ObjectMapper());
        ServiceabilityService serviceabilityService = mock(ServiceabilityService.class);
        when(serviceabilityService.checkForDelivery(
                "411001",
                ServiceabilityService.DEMO_CARRIER
        )).thenReturn(new ServiceabilityResponse(
                "411001",
                ServiceabilityService.DEMO_CARRIER,
                ServiceabilityStatus.SERVICEABLE,
                true,
                true,
                "DEMO_SEED",
                null
        ));
        AiConversationService service = new AiConversationService(
                conversationRepository,
                messageRepository,
                llmClient,
                new ConversationDecisionValidator(confirmationService),
                new ConversationPiiRedactor(),
                confirmationService,
                new ReattemptScheduleParser(),
                serviceabilityService,
                new LanguageScriptValidator()
        );
        return new Fixture(
                conversation,
                shipment,
                messageRepository,
                llmClient,
                serviceabilityService,
                service
        );
    }

    private record Fixture(
            ConversationEntity conversation,
            ShipmentEntity shipment,
            MessageRepository messageRepository,
            LlmClient llmClient,
            ServiceabilityService serviceabilityService,
            AiConversationService service
    ) {
    }

    private ConversationDecisionValidator decisionValidator() {
        return new ConversationDecisionValidator(
                new ConfirmationService(new ObjectMapper())
        );
    }

    private String validScheduleRequest() {
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
        String relativeDate = "tomorrow";
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            date = date.plusDays(1);
            relativeDate = "day after tomorrow";
        }
        return "Please deliver " + relativeDate + " morning";
    }
}
