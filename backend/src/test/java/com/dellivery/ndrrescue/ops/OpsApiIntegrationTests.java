package com.dellivery.ndrrescue.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.action.entity.ActionExecutionEntity;
import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.enums.ActionType;
import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.auth.service.JwtTokenService;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.customerchat.entity.CustomerChatLinkEntity;
import com.dellivery.ndrrescue.customerchat.repository.CustomerChatLinkRepository;
import com.dellivery.ndrrescue.customerchat.service.CustomerChatLinkService;
import com.dellivery.ndrrescue.customerchat.service.CustomerChatProvisioningService;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ndr.repository.NdrEventRepository;
import com.dellivery.ndrrescue.notification.repository.NotificationOutboxRepository;
import com.dellivery.ndrrescue.notification.service.NotificationService;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import com.dellivery.ndrrescue.shipment.repository.ShipmentRepository;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "ai.provider=mock",
        "ingestion.api-token=ingestion-test-token",
        "security.ops.username=ops-test",
        "security.ops.password=strong-test-password",
        "security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@AutoConfigureMockMvc
class OpsApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private NdrEventRepository ndrEventRepository;

    @Autowired
    private ActionExecutionRepository actionExecutionRepository;

    @Autowired
    private CustomerChatLinkRepository customerChatLinkRepository;

    @Autowired
    private NotificationOutboxRepository notificationOutboxRepository;

    @Autowired
    private CustomerChatLinkService customerChatLinkService;

    @Autowired
    private CustomerChatProvisioningService customerChatProvisioningService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private ConversationService conversationService;

    @MockitoBean
    private TmsClient tmsClient;

    @BeforeEach
    void clearOpsFixtures() {
        notificationOutboxRepository.deleteAllInBatch();
        customerChatLinkRepository.deleteAllInBatch();
        actionExecutionRepository.deleteAllInBatch();
        messageRepository.deleteAllInBatch();
        conversationRepository.deleteAllInBatch();
        ndrEventRepository.deleteAllInBatch();
        shipmentRepository.deleteAllInBatch();
    }

    @Test
    void opsRoutesRequireTheExistingOpsJwt() throws Exception {
        mockMvc.perform(get("/api/ops/ndr"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ops/conversations"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ops/dashboard/metrics"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ops/actions/1/reconcile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerRecordAndActionRoutesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/ndr"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/shipments/{awb}", "AWB-1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/conversations"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/actions/{id}", 1))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void evaluatorCanReadAggregateMetricsWithoutAccessToCustomerRecords()
            throws Exception {
        mockMvc.perform(get("/api/evaluator/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNdrs").value(0))
                .andExpect(jsonPath("$.customerName").doesNotExist())
                .andExpect(jsonPath("$.customerPhone").doesNotExist());
    }

    @Test
    void evaluatorNdrAndConversationResponsesMaskCustomerAndShipmentDetails()
            throws Exception {
        ConversationEntity conversation = createConversation(
                "evaluator-privacy",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        ShipmentEntity shipment = conversation.getNdrEvent().getShipment();
        shipment.setCustomerName("Private Evaluator Name");
        shipment.setCustomerPhone("9876543210");
        shipment.setAddressLine1("12 Example Street");
        shipment.setPincode("411001");
        shipmentRepository.saveAndFlush(shipment);
        conversation.getNdrEvent().setAttemptNo(2);
        ndrEventRepository.saveAndFlush(conversation.getNdrEvent());
        String ndrId = conversation.getNdrEvent().getTmsNdrId();
        String awb = shipment.getAwb();

        saveMessage(
                conversation,
                MessageSender.CUSTOMER,
                "Hi Private Evaluator Name, call me at 9876543210 about " + awb
        );
        saveMessage(
                conversation,
                MessageSender.AI,
                "Please deliver to 12 Example Street, Pune 411001"
        );
        saveMessage(
                conversation,
                MessageSender.SYSTEM,
                "Private internal note for Private Evaluator Name"
        );
        createAction(conversation, ActionType.REATTEMPT, ActionStatus.SUCCESS);

        String ndrResponse = mockMvc.perform(get("/api/evaluator/ndr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].ndrId").value(ndrId))
                .andExpect(jsonPath("$.content[0].customerNameMasked")
                        .value("Customer (masked)"))
                .andExpect(jsonPath("$.content[0].phoneNumberMasked")
                        .value("**********"))
                .andExpect(jsonPath("$.content[0].reason")
                        .value("CUSTOMER_NOT_REACHABLE"))
                .andExpect(jsonPath("$.content[0].attemptNo").value(2))
                .andExpect(jsonPath("$.content[0].awb").doesNotExist())
                .andExpect(jsonPath("$.content[0].city").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(ndrResponse.contains("Private Evaluator Name"));
        assertFalse(ndrResponse.contains("9876543210"));
        assertFalse(ndrResponse.contains(awb));
        assertFalse(ndrResponse.contains("Example Street"));
        assertFalse(ndrResponse.contains("411001"));

        String conversationResponse = mockMvc.perform(
                        get("/api/evaluator/ndr/{ndrId}/conversation", ndrId)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ndrId").value(ndrId))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.actions[0].actionType").value("REATTEMPT"))
                .andExpect(jsonPath("$.actions[0].status").value("SUCCESS"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(conversationResponse.contains("Private Evaluator Name"));
        assertFalse(conversationResponse.contains("9876543210"));
        assertFalse(conversationResponse.contains(awb));
        assertFalse(conversationResponse.contains("Example Street"));
        assertFalse(conversationResponse.contains("Pune"));
        assertFalse(conversationResponse.contains("411001"));
    }

    @Test
    void customerChatLinkLoadsOnlyCustomerVisibleMessagesAndAcceptsReplies()
            throws Exception {
        ConversationEntity conversation = createConversation(
                "customer-chat",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        saveMessage(conversation, MessageSender.AI, "Would you like another attempt?");
        saveMessage(conversation, MessageSender.SYSTEM, "Private OPS handoff note.");
        var link = customerChatLinkService.createIfMissing(conversation).orElseThrow();

        mockMvc.perform(get("/api/customer/chat/{token}", link.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName")
                        .value("Customer customer-chat"))
                .andExpect(jsonPath("$.shipmentAwb")
                        .value(conversation.getNdrEvent().getShipment().getAwb()))
                .andExpect(jsonPath("$.conversationStatus").value("AWAITING_CUSTOMER"))
                .andExpect(jsonPath("$.preferredLanguage").value("en"))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].sender").value("AI"))
                .andExpect(jsonPath("$.messages[0].message")
                        .value("Would you like another attempt?"));

        mockMvc.perform(post(
                                "/api/customer/chat/{token}/messages",
                                link.token()
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(3))
                .andExpect(jsonPath("$.messages[1].sender").value("CUSTOMER"))
                .andExpect(jsonPath("$.messages[1].message").value("Hello"));

        mockMvc.perform(get(
                                "/api/customer/chat/{token}/messages",
                                link.token()
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void customerChatPersistsLanguageAndNativeScriptOverridesSelectedLanguage()
            throws Exception {
        ConversationEntity conversation = createConversation(
                "customer-chat-language",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        var link = customerChatLinkService.createIfMissing(conversation).orElseThrow();

        mockMvc.perform(post(
                                "/api/customer/chat/{token}/messages",
                                link.token()
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"எனது பார்சல் எங்கே?\","
                                + "\"preferredLanguage\":\"en\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("ta"))
                .andExpect(jsonPath("$.messages[1].message")
                        .value(org.hamcrest.Matchers.containsString("நேரடி")));

        mockMvc.perform(get("/api/customer/chat/{token}", link.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("ta"));

        mockMvc.perform(post(
                                "/api/customer/chat/{token}/messages",
                                link.token()
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"mera parcel kahan hai\","
                                + "\"preferredLanguage\":\"hi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("hi"));
    }

    @Test
    void customerChatRejectsUnsupportedLanguageWithoutSavingMessage()
            throws Exception {
        ConversationEntity conversation = createConversation(
                "customer-chat-invalid-language",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        var link = customerChatLinkService.createIfMissing(conversation).orElseThrow();

        mockMvc.perform(post(
                                "/api/customer/chat/{token}/messages",
                                link.token()
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\",\"preferredLanguage\":\"fr\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(
                                "/api/customer/chat/{token}/messages",
                                link.token()
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void opsCanRetrieveAnActiveChatLinkButCustomerTokenIsNeverStoredInOutbox()
            throws Exception {
        ConversationEntity conversation = createConversation(
                "customer-chat-ops-link",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        var link = customerChatLinkService.createIfMissing(conversation).orElseThrow();
        notificationService.enqueueCustomerChatLink(link.entity(), link.chatUrl());
        var outbox = notificationOutboxRepository
                .findByCustomerChatLink_Id(link.entity().getId())
                .orElseThrow();

        assertFalse(outbox.getEncryptedPayload().contains(link.token()));

        mockMvc.perform(get(
                                "/api/ops/customer-chat-links/conversations/{id}",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + opsToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatUrl").value(link.chatUrl()))
                .andExpect(jsonPath("$.linkStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.notificationStatus").value("PENDING"));

        mockMvc.perform(get(
                        "/api/ops/customer-chat-links/conversations/{id}",
                        conversation.getId()
                ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void opsLinkRequestCreatesLinkForAnExistingConversationWithoutOne() throws Exception {
        ConversationEntity conversation = createConversation(
                "customer-chat-legacy",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        assertTrue(customerChatLinkRepository
                .findByConversation_Id(conversation.getId())
                .isEmpty());

        mockMvc.perform(get(
                                "/api/ops/customer-chat-links/conversations/{id}",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + opsToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatUrl").isNotEmpty())
                .andExpect(jsonPath("$.linkStatus").value("ACTIVE"));

        var link = customerChatLinkRepository
                .findByConversation_Id(conversation.getId())
                .orElseThrow();
        assertTrue(notificationOutboxRepository
                .findByCustomerChatLink_Id(link.getId())
                .isPresent());
    }

    @Test
    void expiredCustomerChatLinkIsRejected() throws Exception {
        ConversationEntity conversation = createConversation(
                "customer-chat-expired",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        var link = customerChatLinkService.createIfMissing(conversation).orElseThrow();
        CustomerChatLinkEntity expired = link.entity();
        expired.setExpiresAt(java.time.Instant.now().minusSeconds(1));
        customerChatLinkRepository.saveAndFlush(expired);

        mockMvc.perform(get("/api/customer/chat/{token}", link.token()))
                .andExpect(status().isGone());
    }

    @Test
    void duplicateNdrProvisioningCreatesOnlyOneConversationLinkAndNotification() {
        ShipmentEntity shipment = new ShipmentEntity();
        shipment.setAwb("customer-chat-idempotency-" + UUID.randomUUID());
        shipment.setCustomerName("Customer idempotency");
        shipment = shipmentRepository.saveAndFlush(shipment);
        NdrEventEntity ndrEvent = createNdrForShipment(
                shipment,
                "customer-chat-idempotency",
                "OPEN",
                "CUSTOMER_NOT_REACHABLE"
        );

        customerChatProvisioningService.provisionForNdr(ndrEvent.getTmsNdrId());
        customerChatProvisioningService.provisionForNdr(ndrEvent.getTmsNdrId());

        ConversationEntity conversation = conversationRepository
                .findByNdrEvent_TmsNdrId(ndrEvent.getTmsNdrId())
                .orElseThrow();
        assertEquals(1, conversationRepository.count());
        assertEquals(1, messageRepository.count());
        assertEquals(1, customerChatLinkRepository.count());
        assertEquals(1, notificationOutboxRepository.count());
        assertEquals(
                conversation.getId(),
                customerChatLinkRepository.findByConversation_Id(conversation.getId())
                        .orElseThrow()
                        .getConversation()
                        .getId()
        );
    }

    @Test
    void ndrListingFiltersInTheDatabaseAndReturnsPaginationMetadata() throws Exception {
        ConversationEntity matching = createConversation(
                "ndr-match",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        createConversation(
                "ndr-other",
                ConversationState.AWAITING_CUSTOMER,
                "CLOSED",
                "ADDRESS_ISSUE",
                "PREPAID",
                "Mumbai",
                "hi"
        );
        String token = opsToken();

        mockMvc.perform(get("/api/ops/ndr")
                        .header("Authorization", "Bearer " + token)
                        .param("status", "OPEN")
                        .param("reason", "CUSTOMER_NOT_REACHABLE")
                        .param("paymentMode", "COD")
                        .param("city", "Pune")
                        .param("awb", "ops-awb-ndr-match")
                        .param("conversationState", "AWAITING_CUSTOMER")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].ndrId")
                        .value(matching.getNdrEvent().getTmsNdrId()))
                .andExpect(jsonPath("$.content[0].awb")
                        .value(matching.getNdrEvent().getShipment().getAwb()))
                .andExpect(jsonPath("$.content[0].conversationState")
                        .value("AWAITING_CUSTOMER"))
                .andExpect(jsonPath("$.content[0].conversationId")
                        .value(matching.getId()))
                .andExpect(jsonPath("$.content[0].status").value("OPEN"))
                .andExpect(jsonPath("$.content[0].city").value("Pune"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));

        mockMvc.perform(get("/api/ops/ndr")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "0")
                        .param("size", "101"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/ops/ndr")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void conversationListAndDetailIncludeLastMessageAndActionTimeline() throws Exception {
        ConversationEntity conversation = createConversation(
                "conversation-list",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        saveMessage(conversation, MessageSender.CUSTOMER, "Please try tomorrow.");
        saveMessage(conversation, MessageSender.AI, "Would morning work for you?");
        createAction(conversation, ActionType.REATTEMPT, ActionStatus.SUCCESS);
        String token = opsToken();
        String today = LocalDate.now().toString();

        mockMvc.perform(get("/api/ops/conversations")
                        .header("Authorization", "Bearer " + token)
                        .param("state", "AWAITING_CUSTOMER")
                        .param("language", "en")
                        .param("humanTakeover", "false")
                        .param("reason", "CUSTOMER_NOT_REACHABLE")
                        .param("awb", "ops-awb-conversation-list")
                        .param("createdFrom", today)
                        .param("createdTo", today)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].conversationId")
                        .value(conversation.getId()))
                .andExpect(jsonPath("$.content[0].lastMessage")
                        .value("Would morning work for you?"))
                .andExpect(jsonPath("$.content[0].updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.content[0].state").value("AWAITING_CUSTOMER"));

        mockMvc.perform(get("/api/ops/conversations")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get(
                                "/api/ops/conversations/{id}",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(conversation.getId()))
                .andExpect(jsonPath("$.ndrId")
                        .value(conversation.getNdrEvent().getTmsNdrId()))
                .andExpect(jsonPath("$.awb")
                        .value(conversation.getNdrEvent().getShipment().getAwb()))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].sender").value("CUSTOMER"))
                .andExpect(jsonPath("$.messages[1].sender").value("AI"))
                .andExpect(jsonPath("$.actions.length()").value(1))
                .andExpect(jsonPath("$.actions[0].actionType").value("REATTEMPT"))
                .andExpect(jsonPath("$.actions[0].status").value("SUCCESS"));
    }

    @Test
    void takeoverRecordsEventBlocksAiAndOpsReplyWorksUntilExplicitResume()
            throws Exception {
        ConversationEntity conversation = createConversation(
                "takeover",
                ConversationState.AWAITING_CONFIRMATION,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        conversation.setPendingAction(com.dellivery.ndrrescue.ai.enums.ProposedAction.REATTEMPT);
        conversation.setPendingActionDetails(
                "{\"action\":\"REATTEMPT\",\"requestId\":\"" + UUID.randomUUID()
                        + "\",\"date\":\"2026-12-24\",\"slot\":\"morning\",\"note\":\"test\"}"
        );
        conversationRepository.saveAndFlush(conversation);
        String token = opsToken();

        mockMvc.perform(post(
                                "/api/ops/conversations/{id}/takeover",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(
                                "/api/ops/conversations/{id}/takeover",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(
                                "/api/ops/conversations/{id}/messages",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Our team will help with your delivery.\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(
                                "/api/conversations/{id}/messages",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Yes, please\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get(
                                "/api/ops/conversations/{id}",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("HUMAN_HANDOFF"))
                .andExpect(jsonPath("$.humanTakeover").value(true))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].sender").value("SYSTEM"))
                .andExpect(jsonPath("$.messages[1].sender").value("OPS"));

        var chatLink = customerChatLinkService
                .createIfMissing(conversation)
                .orElseThrow();
        mockMvc.perform(post(
                                "/api/customer/chat/{token}/messages",
                                chatLink.token()
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"நாளை டெலிவரி செய்யுங்கள்.\","
                                + "\"preferredLanguage\":\"en\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("HUMAN_HANDOFF"))
                .andExpect(jsonPath("$.preferredLanguage").value("ta"))
                .andExpect(jsonPath("$.messages.length()").value(2));
        mockMvc.perform(get(
                                "/api/ops/conversations/{id}",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(3))
                .andExpect(jsonPath("$.messages[2].sender").value("CUSTOMER"))
                .andExpect(jsonPath("$.messages[2].text")
                        .value("நாளை டெலிவரி செய்யுங்கள்."));

        mockMvc.perform(post(
                                "/api/ops/conversations/{id}/resume",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(
                                "/api/ops/conversations/{id}",
                                conversation.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("AWAITING_CUSTOMER"))
                .andExpect(jsonPath("$.humanTakeover").value(false))
                .andExpect(jsonPath("$.messages[3].sender").value("SYSTEM"));
    }

    @Test
    void dashboardMetricsCountEachShipmentOnceAndCalculateRescueRate()
            throws Exception {
        ConversationEntity rescued = createConversation(
                "metric-rescued",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        createNdrForShipment(
                rescued.getNdrEvent().getShipment(),
                "metric-rescued-duplicate",
                "OPEN",
                "CUSTOMER_NOT_REACHABLE"
        );
        ConversationEntity rto = createConversation(
                "metric-rto",
                ConversationState.AWAITING_CUSTOMER,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        conversationService.takeOverConversation(rescued.getId());
        createAction(rescued, ActionType.REATTEMPT, ActionStatus.SUCCESS);
        createAction(rto, ActionType.RTO, ActionStatus.SUCCESS);
        String token = opsToken();

        mockMvc.perform(get("/api/ops/dashboard/metrics")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNdrs").value(3))
                .andExpect(jsonPath("$.openNdrs").value(3))
                .andExpect(jsonPath("$.totalConversations").value(2))
                .andExpect(jsonPath("$.rescuedShipments").value(1))
                .andExpect(jsonPath("$.rtoCount").value(1))
                .andExpect(jsonPath("$.pendingConversations").value(1))
                .andExpect(jsonPath("$.humanTakeovers").value(1))
                .andExpect(jsonPath("$.rescueRate").value(50.0));
    }

    @Test
    void unknownActionQueueUsesSafeReadBackReconciliationWithoutRepeatingWrite()
            throws Exception {
        ConversationEntity proven = createConversation(
                "unknown-proven",
                ConversationState.ACTION_UNKNOWN,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        ConversationEntity inconclusive = createConversation(
                "unknown-inconclusive",
                ConversationState.ACTION_UNKNOWN,
                "OPEN",
                "CUSTOMER_NOT_REACHABLE",
                "COD",
                "Pune",
                "en"
        );
        LocalDate scheduledDate = LocalDate.of(2026, 12, 24);
        ActionExecutionEntity provenAction = createUnknownReattempt(
                proven,
                scheduledDate,
                "morning"
        );
        ActionExecutionEntity inconclusiveAction = createUnknownReattempt(
                inconclusive,
                scheduledDate,
                "evening"
        );
        ObjectMapper mapper = new ObjectMapper();
        JsonNode positiveShipment = mapper.readTree(
                "{\"timeline\":[{\"event\":\"reattempt scheduled\","
                        + "\"status\":\"accepted\",\"date\":\"" + scheduledDate
                        + "\",\"slot\":\"morning\"}]}"
        );
        JsonNode noEvidence = mapper.readTree("{\"status\":\"IN_TRANSIT\"}");
        when(tmsClient.getShipment(proven.getNdrEvent().getShipment().getAwb()))
                .thenReturn(positiveShipment);
        when(tmsClient.getShipment(inconclusive.getNdrEvent().getShipment().getAwb()))
                .thenReturn(noEvidence);
        String token = opsToken();

        mockMvc.perform(get("/api/ops/actions/unknown")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(post(
                                "/api/ops/actions/{id}/reconcile",
                                provenAction.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        mockMvc.perform(post(
                                "/api/ops/actions/{id}/reconcile",
                                inconclusiveAction.getId()
                        )
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNKNOWN"));
        mockMvc.perform(get("/api/ops/actions/unknown")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].actionId").value(inconclusiveAction.getId()));

        verify(tmsClient).getShipment(proven.getNdrEvent().getShipment().getAwb());
        verify(tmsClient).getShipment(inconclusive.getNdrEvent().getShipment().getAwb());
        verify(tmsClient, never()).postReattempt(
                anyString(),
                any(ReattemptRequest.class),
                anyString()
        );
    }

    private ConversationEntity createConversation(
            String suffix,
            ConversationState state,
            String ndrStatus,
            String reason,
            String paymentMode,
            String city,
            String language
    ) {
        ShipmentEntity shipment = new ShipmentEntity();
        shipment.setAwb("ops-awb-" + suffix + "-" + UUID.randomUUID());
        shipment.setCustomerName("Customer " + suffix);
        shipment.setPaymentMode(paymentMode);
        shipment.setCity(city);
        shipment = shipmentRepository.saveAndFlush(shipment);
        NdrEventEntity ndrEvent = createNdrForShipment(
                shipment,
                "ops-ndr-" + suffix,
                ndrStatus,
                reason
        );
        ConversationEntity conversation = new ConversationEntity();
        conversation.setNdrEvent(ndrEvent);
        conversation.setState(state);
        conversation.setLanguage(language);
        return conversationRepository.saveAndFlush(conversation);
    }

    private NdrEventEntity createNdrForShipment(
            ShipmentEntity shipment,
            String ndrId,
            String status,
            String reason
    ) {
        NdrEventEntity event = new NdrEventEntity();
        event.setTmsNdrId(ndrId + "-" + UUID.randomUUID());
        event.setShipment(shipment);
        event.setStatus(status);
        event.setReasonCode(reason);
        return ndrEventRepository.saveAndFlush(event);
    }

    private void saveMessage(
            ConversationEntity conversation,
            MessageSender sender,
            String text
    ) {
        MessageEntity message = new MessageEntity();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setContent(text);
        messageRepository.saveAndFlush(message);
    }

    private ActionExecutionEntity createAction(
            ConversationEntity conversation,
            ActionType type,
            ActionStatus status
    ) {
        ActionExecutionEntity action = new ActionExecutionEntity();
        action.setConversation(conversation);
        action.setAwb(conversation.getNdrEvent().getShipment().getAwb());
        action.setActionType(type);
        action.setStatus(status);
        action.setIdempotencyKey("ops-test-" + UUID.randomUUID());
        action.setRequestPayload("{}");
        return actionExecutionRepository.saveAndFlush(action);
    }

    private ActionExecutionEntity createUnknownReattempt(
            ConversationEntity conversation,
            LocalDate date,
            String slot
    ) {
        ActionExecutionEntity action = createAction(
                conversation,
                ActionType.REATTEMPT,
                ActionStatus.UNKNOWN
        );
        action.setRequestPayload(
                "{\"date\":\"" + date + "\",\"slot\":\"" + slot
                        + "\",\"note\":\"confirmed\"}"
        );
        return actionExecutionRepository.saveAndFlush(action);
    }

    private String opsToken() {
        return jwtTokenService.issueToken("ops-test").accessToken();
    }
}
