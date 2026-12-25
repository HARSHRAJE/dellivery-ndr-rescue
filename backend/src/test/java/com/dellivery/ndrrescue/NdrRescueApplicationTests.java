package com.dellivery.ndrrescue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dellivery.ndrrescue.auth.service.JwtTokenService;
import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.PaymentSwitchRequest;
import com.dellivery.ndrrescue.action.dto.RtoRequest;
import com.dellivery.ndrrescue.action.enums.ActionType;
import com.dellivery.ndrrescue.action.enums.ActionStatus;
import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.action.service.ActionExecutionService;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConversationMessageService;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.customerchat.repository.CustomerChatLinkRepository;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ndr.repository.NdrEventRepository;
import com.dellivery.ndrrescue.serviceability.dto.UpdateServiceabilityRequest;
import com.dellivery.ndrrescue.serviceability.entity.PincodeServiceability;
import com.dellivery.ndrrescue.serviceability.repository.PincodeServiceabilityRepository;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import com.dellivery.ndrrescue.shipment.repository.ShipmentRepository;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import com.dellivery.ndrrescue.tms.client.TmsRequestTimeoutException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
		"ai.provider=mock",
		"ingestion.api-token=ingestion-test-token",
		"webhook.ndr.path-secret=callback-test-secret-0123456789-abcdef",
		"security.ops.username=ops-test",
		"security.ops.password=strong-test-password",
		"security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@AutoConfigureMockMvc
class NdrRescueApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtTokenService jwtTokenService;

	@Autowired
	private BearerTokenResolver bearerTokenResolver;

	@Autowired
	private ConversationRepository conversationRepository;

	@Autowired
	private MessageRepository messageRepository;

	@Autowired
	private ShipmentRepository shipmentRepository;

	@Autowired
	private NdrEventRepository ndrEventRepository;

	@Autowired
	private CustomerChatLinkRepository customerChatLinkRepository;

	@Autowired
	private ActionExecutionRepository actionExecutionRepository;

	@Autowired
	private PincodeServiceabilityRepository pincodeServiceabilityRepository;

	@Autowired
	private ConversationService conversationService;

	@Autowired
	private ConversationMessageService conversationMessageService;

	@Autowired
	private ActionExecutionService actionExecutionService;

	@MockitoBean
	private TmsClient tmsClient;

	@Test
	void contextLoads() {
	}

	@Test
	void loginIssuesJwtAndNdrRoutesRejectMissingOrNonJwtTokens() throws Exception {
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"ops-test\",\"password\":\"strong-test-password\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").isNumber());

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"ops-test\",\"password\":\"wrong-password\"}"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/ndr"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/ndr")
						.header("Authorization", "Bearer ingestion-test-token"))
				.andExpect(status().isUnauthorized());

		String jwt = jwtTokenService.issueToken("ops-test").accessToken();
		mockMvc.perform(get("/api/ndr")
						.header("Authorization", "Bearer " + jwt)
						.param("page", "0")
						.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isArray())
				.andExpect(jsonPath("$.size").value(1));
	}

	@Test
	void loginPreflightAllowsTheOpsFrontendOrigin() throws Exception {
		mockMvc.perform(options("/api/auth/login")
						.header("Origin", "http://localhost:3000")
						.header("Access-Control-Request-Method", "POST")
						.header("Access-Control-Request-Headers", "content-type"))
				.andExpect(status().isOk())
				.andExpect(header().string(
						"Access-Control-Allow-Origin",
						"http://localhost:3000"
				))
				.andExpect(header().string(
						"Access-Control-Allow-Methods",
						org.hamcrest.Matchers.containsString("POST")
				));
	}

	@Test
	void retrievalRoutesValidatePaginationAndReturnNotFound() throws Exception {
		String jwt = jwtTokenService.issueToken("ops-test").accessToken();
		mockMvc.perform(get("/api/ndr")
						.header("Authorization", "Bearer " + jwt)
						.param("page", "-1"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/api/ndr/absent")
						.header("Authorization", "Bearer " + jwt))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/shipments/absent")
						.header("Authorization", "Bearer " + jwt))
				.andExpect(status().isNotFound());
	}

	@Test
	void ingestionBearerTokenIsLeftForItsExistingAuthorizationInterceptor() {
		MockHttpServletRequest request = new MockHttpServletRequest(
				"POST",
				"/api/ingestion/ndr"
		);
		request.setServletPath("/api/ingestion/ndr");
		request.addHeader("Authorization", "Bearer ingestion-test-token");

		assertNull(bearerTokenResolver.resolve(request));

		MockHttpServletRequest webhookRequest = new MockHttpServletRequest(
				"POST",
				"/api/webhooks/ndr/callback-test-secret-0123456789-abcdef"
		);
		assertNull(bearerTokenResolver.resolve(webhookRequest));
	}

	@Test
	void webhookPersistsNdrBeforeAcceptingAndTreatsDuplicateDeliveryIdempotently()
			throws Exception {
		String suffix = UUID.randomUUID().toString();
		String ndrId = "webhook-ndr-" + suffix;
		String awb = "webhook-awb-" + suffix;
		String requestBody = """
				{
				  "ndr_id": "%s",
				  "awb": "%s",
				  "reason_code": "CUSTOMER_UNAVAILABLE",
				  "attempt_no": 1,
				  "payment_mode": "COD",
				  "customer": {
				    "name": "Rahul",
				    "preferred_language": "en"
				  },
				  "address": {
				    "city": "Pune",
				    "pincode": "411001"
				  }
				}
				""".formatted(ndrId, awb);

		mockMvc.perform(post("/api/webhooks/ndr/{secret}", "wrong-secret")
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestBody))
				.andExpect(status().isNotFound());

		mockMvc.perform(post(
						"/api/webhooks/ndr/{secret}",
						"callback-test-secret-0123456789-abcdef"
				)
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestBody))
				.andExpect(status().isAccepted());
		var persisted = ndrEventRepository.findByTmsNdrId(ndrId).orElseThrow();

		mockMvc.perform(post(
						"/api/webhooks/ndr/{secret}",
						"callback-test-secret-0123456789-abcdef"
				)
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestBody))
				.andExpect(status().isAccepted());
		assertEquals(
				persisted.getId(),
				ndrEventRepository.findByTmsNdrId(ndrId).orElseThrow().getId()
		);
		ConversationEntity provisioned = null;
		for (int attempt = 0; attempt < 100 && provisioned == null; attempt++) {
			provisioned = conversationRepository.findByNdrEvent_TmsNdrId(ndrId)
					.orElse(null);
			if (provisioned == null) {
				Thread.sleep(50);
			}
		}
		assertNotNull(provisioned, "webhook should asynchronously provision a conversation");
		assertTrue(customerChatLinkRepository
				.findByConversation_Id(provisioned.getId())
				.isPresent());

		mockMvc.perform(post(
						"/api/webhooks/ndr/{secret}",
						"callback-test-secret-0123456789-abcdef"
				)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"ndr_id\":\" \",\"awb\":\"awb-invalid\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	@Transactional
	void persistsConversationAndMessagesAndEnforcesOneConversationPerNdr() {
		String suffix = UUID.randomUUID().toString();
		ShipmentEntity shipment = new ShipmentEntity();
		shipment.setAwb("conversation-awb-" + suffix);
		shipment = shipmentRepository.saveAndFlush(shipment);

		NdrEventEntity ndrEvent = new NdrEventEntity();
		ndrEvent.setTmsNdrId("conversation-ndr-" + suffix);
		ndrEvent.setShipment(shipment);
		ndrEvent.setStatus("OPEN");
		ndrEvent = ndrEventRepository.saveAndFlush(ndrEvent);

		ConversationEntity conversation = new ConversationEntity();
		conversation.setNdrEvent(ndrEvent);
		conversation.setState(ConversationState.INITIATED);
		conversation.setLanguage("en");
		conversation = conversationRepository.saveAndFlush(conversation);

		MessageEntity message = new MessageEntity();
		message.setConversation(conversation);
		message.setSender(MessageSender.CUSTOMER);
		message.setContent("Please reschedule my delivery.");
		message = messageRepository.saveAndFlush(message);

		ConversationEntity persisted = conversationRepository
				.findByNdrEvent_TmsNdrId(ndrEvent.getTmsNdrId())
				.orElseThrow();
		assertEquals(conversation.getId(), persisted.getId());
		assertEquals(ConversationState.INITIATED, persisted.getState());
		assertNotNull(persisted.getCreatedAt());
		assertNotNull(persisted.getUpdatedAt());

		var messages = messageRepository
				.findByConversation_IdOrderByCreatedAtAsc(conversation.getId());
		assertEquals(1, messages.size());
		assertEquals(message.getId(), messages.get(0).getId());
		assertEquals(MessageSender.CUSTOMER, messages.get(0).getSender());
		assertNotNull(messages.get(0).getCreatedAt());

		ConversationEntity duplicate = new ConversationEntity();
		duplicate.setNdrEvent(ndrEvent);
		duplicate.setState(ConversationState.INITIATED);
		assertThrows(
				DataIntegrityViolationException.class,
				() -> conversationRepository.saveAndFlush(duplicate)
		);
	}

	@Test
	void serviceabilityLookupIsPublicAndOpsUpdatesAreProtected() throws Exception {
		String pincode = nextPincode();

		mockMvc.perform(get("/api/serviceability/{pincode}", pincode))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("UNKNOWN"))
				.andExpect(jsonPath("$[0].carrierCode")
						.value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$[0].source").value("NO_DATA"));
		mockMvc.perform(get("/api/serviceability/123"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(put(
						"/api/ops/serviceability/{pincode}/{carrierCode}",
						pincode,
						"DEMO_COURIER"
				).contentType(MediaType.APPLICATION_JSON)
						.content("{\"serviceable\":true,\"codAvailable\":true,"
								+ "\"prepaidAvailable\":true}"))
				.andExpect(status().isUnauthorized());

		String token = jwtTokenService.issueToken("ops-test").accessToken();
		mockMvc.perform(put(
						"/api/ops/serviceability/{pincode}/{carrierCode}",
						pincode,
						"DEMO_COURIER"
				).contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"serviceable\":true,\"codAvailable\":true,"
								+ "\"prepaidAvailable\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SERVICEABLE"))
				.andExpect(jsonPath("$.source").value("OPS_MANAGED"));
		mockMvc.perform(put(
						"/api/ops/serviceability/{pincode}/{carrierCode}",
						pincode,
						"DEMO_COURIER"
				).contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"serviceable\":false,\"codAvailable\":true,"
								+ "\"prepaidAvailable\":false}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void opsCanStartConversationReceiveCustomerMessageAndReadHistory() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String pincode = nextPincode();
		saveServiceability(pincode, true);
		ShipmentEntity shipment = new ShipmentEntity();
		shipment.setAwb("conversation-flow-awb-" + suffix);
		shipment.setCustomerName("Test Customer");
		shipment.setPreferredLanguage("en");
		shipment.setPincode(pincode);
		shipment = shipmentRepository.saveAndFlush(shipment);

		NdrEventEntity ndrEvent = new NdrEventEntity();
		ndrEvent.setTmsNdrId("conversation-flow-ndr-" + suffix);
		ndrEvent.setShipment(shipment);
		ndrEvent.setReasonCode("CUSTOMER_NOT_REACHABLE");
		ndrEvent.setStatus("OPEN");
		ndrEvent = ndrEventRepository.saveAndFlush(ndrEvent);

		String token = jwtTokenService.issueToken("ops-test").accessToken();
		mockMvc.perform(post("/api/conversations")
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"ndrId\":\"" + ndrEvent.getTmsNdrId() + "\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.ndrId").value(ndrEvent.getTmsNdrId()))
				.andExpect(jsonPath("$.awb").value(shipment.getAwb()))
				.andExpect(jsonPath("$.state").value("AWAITING_CUSTOMER"))
				.andExpect(jsonPath("$.messages.length()").value(1))
				.andExpect(jsonPath("$.messages[0].sender").value("AI"))
				.andExpect(jsonPath("$.messages[0].text")
						.value("Our demo records mark your delivery PIN code as serviceable, "
								+ "but this is not verified courier coverage. "
								+ "Would you like to request redelivery?"));

		ConversationEntity conversation = conversationRepository
				.findByNdrEvent_TmsNdrId(ndrEvent.getTmsNdrId())
				.orElseThrow();

		mockMvc.perform(post("/api/conversations")
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"ndrId\":\"" + ndrEvent.getTmsNdrId() + "\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(conversation.getId()))
				.andExpect(jsonPath("$.messages.length()").value(1));

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"" + "x".repeat(2001) + "\"}"))
				.andExpect(status().isBadRequest());

		when(tmsClient.postReattempt(
				eq(shipment.getAwb()),
				any(ReattemptRequest.class),
				anyString()
		)).thenReturn("{\"status\":\"accepted\"}");

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Please deliver "
								+ validSchedulePhrase()
								+ " morning\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CONFIRMATION"))
				.andExpect(jsonPath("$.messages.length()").value(3))
				.andExpect(jsonPath("$.messages[1].sender").value("CUSTOMER"))
				.andExpect(jsonPath("$.messages[1].text")
						.value("Please deliver " + validSchedulePhrase() + " morning"))
				.andExpect(jsonPath("$.messages[2].sender").value("AI"))
				.andExpect(jsonPath("$.messages[2].text")
						.value(org.hamcrest.Matchers.containsString("morning slot")));
		conversation = conversationRepository.findById(conversation.getId()).orElseThrow();
		assertEquals(ProposedAction.REATTEMPT, conversation.getPendingAction());
		assertTrue(conversation.getPendingActionDetails().contains("\"slot\":\"morning\""));
		verify(tmsClient, never()).postReattempt(
				anyString(),
				any(ReattemptRequest.class),
				anyString()
		);

		mockMvc.perform(get("/api/conversations/{id}", conversation.getId())
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(conversation.getId()));

		mockMvc.perform(get("/api/conversations/{id}/messages", conversation.getId())
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3));

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("RESOLVED"))
				.andExpect(jsonPath("$.messages.length()").value(7))
				.andExpect(jsonPath("$.messages[6].sender").value("AI"))
				.andExpect(jsonPath("$.messages[6].text")
						.value("Your request has been successfully processed."));

		conversation = conversationRepository.findById(conversation.getId()).orElseThrow();
		assertNull(conversation.getPendingAction());
		assertNull(conversation.getPendingActionDetails());
		assertEquals(ConversationState.RESOLVED, conversation.getState());
		var execution = actionExecutionRepository
				.findByConversation_IdOrderByCreatedAtDesc(conversation.getId())
				.get(0);
		assertEquals(ActionStatus.SUCCESS, execution.getStatus());
		mockMvc.perform(get("/api/actions/{id}", execution.getId())
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUCCESS"));
		mockMvc.perform(get(
						"/api/actions/conversation/{conversationId}",
						conversation.getId()
				).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		verify(tmsClient).postReattempt(
				eq(shipment.getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);
		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isConflict());
		mockMvc.perform(post(
						"/api/actions/{id}/reconcile",
						execution.getId()
				)
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"outcome\":\"CONFIRMED_NOT_APPLIED\"}"))
				.andExpect(status().isConflict());
		verify(tmsClient).postReattempt(
				eq(shipment.getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);
		mockMvc.perform(post("/api/conversations/{id}/takeover", conversation.getId())
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());
		assertTrue(conversationRepository.findById(conversation.getId())
				.orElseThrow()
				.isHumanTakeover());
		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Please help\"}"))
				.andExpect(status().isConflict());

		assertEquals(
				8,
				messageRepository
						.findByConversation_IdOrderByCreatedAtAsc(conversation.getId())
						.size()
		);
		assertNotNull(conversation.getCreatedAt());
	}

	@Test
	void conversationEndpointsRequireOpsJwt() throws Exception {
		mockMvc.perform(get("/api/conversations/1"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/actions/1"))
				.andExpect(status().isUnauthorized());

		String token = jwtTokenService.issueToken("ops-test").accessToken();
		mockMvc.perform(get("/api/conversations/{id}", Long.MAX_VALUE)
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/conversations")
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"ndrId\":\" \"}"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/conversations")
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"ndrId\":\"missing-ndr\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void tmsValidationErrorPersistsFailedExecution() throws Exception {
		ConversationEntity conversation = awaitingConfirmedReattempt("failed");
		String token = jwtTokenService.issueToken("ops-test").accessToken();
		doThrow(WebClientResponseException.create(
				400,
				"validation error",
				HttpHeaders.EMPTY,
				"invalid request".getBytes(StandardCharsets.UTF_8),
				StandardCharsets.UTF_8
		)).when(tmsClient).postReattempt(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CUSTOMER"));

		var execution = actionExecutionRepository
				.findByConversation_IdOrderByCreatedAtDesc(conversation.getId())
				.get(0);
		assertEquals(ActionStatus.FAILED, execution.getStatus());
		assertEquals("TMS returned HTTP 400", execution.getErrorMessage());
	}

	@Test
	void tmsTimeoutPersistsUnknownAndPreventsAnotherWrite() throws Exception {
		ConversationEntity conversation = awaitingConfirmedReattempt("unknown");
		String token = jwtTokenService.issueToken("ops-test").accessToken();
		doThrow(new TmsRequestTimeoutException(
				"TMS write timed out",
				new java.util.concurrent.TimeoutException()
		)).when(tmsClient).postReattempt(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("ACTION_UNKNOWN"));

		var execution = actionExecutionRepository
				.findByConversation_IdOrderByCreatedAtDesc(conversation.getId())
				.get(0);
		assertEquals(ActionStatus.UNKNOWN, execution.getStatus());
		verify(tmsClient).getShipment(conversation.getNdrEvent().getShipment().getAwb());

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isConflict());
		mockMvc.perform(post(
						"/api/actions/{id}/reconcile",
						execution.getId()
				)
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"outcome\":\"CONFIRMED_NOT_APPLIED\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("FAILED"));
		assertEquals(
				ConversationState.AWAITING_CUSTOMER,
				conversationRepository.findById(conversation.getId()).orElseThrow().getState()
		);
		verify(tmsClient).postReattempt(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);
	}

	@Test
	void confirmedAddressCorrectionValidatesPincodeAndExecutesOnlyAfterConfirmation()
			throws Exception {
		ConversationEntity conversation = awaitingCustomerConversation("address");
		String token = jwtTokenService.issueToken("ops-test").accessToken();
		JsonNode serviceability = new ObjectMapper()
				.readTree("{\"serviceable\":true}");
		when(tmsClient.getPincodeServiceability("600001")).thenReturn(serviceability);

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"My address is wrong\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("COLLECTING_INFORMATION"));
		verify(tmsClient, never()).postAddressCorrection(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(AddressCorrectionRequest.class),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/address", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"line1\":\"1 Main St\",\"landmark\":\"Near park\","
								+ "\"city\":\"Chennai\",\"pincode\":\"600001\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CONFIRMATION"))
				.andExpect(jsonPath("$.messages[-1].text").value(
						"Please confirm this corrected delivery address: "
								+ "1 Main St, Near park, Chennai 600001. "
								+ "Reply yes to confirm or no to cancel."
				));

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("RESOLVED"));

		verify(tmsClient).postAddressCorrection(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				eq(new AddressCorrectionRequest(
						"1 Main St",
						"Near park",
						"Chennai",
						"600001"
				)),
				anyString()
		);
		var execution = actionExecutionRepository
				.findByConversation_IdOrderByCreatedAtDesc(conversation.getId())
				.get(0);
		assertEquals(ActionType.ADDRESS_CORRECTION, execution.getActionType());
		assertEquals(ActionStatus.SUCCESS, execution.getStatus());

		mockMvc.perform(get("/api/conversations/{id}/actions", conversation.getId())
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.actions[0].actionType").value("ADDRESS_CORRECTION"))
				.andExpect(jsonPath("$.actions[0].status").value("SUCCESS"))
				.andExpect(jsonPath("$.actions[0].createdAt").isNotEmpty());
	}

	@Test
	void unserviceableAddressPincodeCannotBeConfirmedOrWritten() throws Exception {
		ConversationEntity conversation = awaitingCustomerConversation("bad-address");
		String token = jwtTokenService.issueToken("ops-test").accessToken();
		when(tmsClient.getPincodeServiceability("600001"))
				.thenReturn(new ObjectMapper().readTree("{\"serviceable\":false}"));

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"My address is wrong\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("COLLECTING_INFORMATION"));
		mockMvc.perform(post("/api/conversations/{id}/address", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"line1\":\"1 Main St\",\"landmark\":\"\","
								+ "\"city\":\"Chennai\",\"pincode\":\"600001\"}"))
				.andExpect(status().isUnprocessableEntity());

		verify(tmsClient, never()).postAddressCorrection(
				anyString(),
				any(AddressCorrectionRequest.class),
				anyString()
		);
		assertEquals(
				ConversationState.COLLECTING_INFORMATION,
				conversationRepository.findById(conversation.getId()).orElseThrow().getState()
		);
	}

	@Test
	void paymentSwitchAndRtoRequireConfirmationAndUseTheirDocumentedWrites()
			throws Exception {
		ConversationEntity payment = awaitingCustomerConversation("payment");
		ConversationEntity rto = awaitingCustomerConversation("rto");
		String token = jwtTokenService.issueToken("ops-test").accessToken();

		mockMvc.perform(post("/api/conversations/{id}/messages", payment.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"I want to pay online\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CONFIRMATION"));
		verify(tmsClient, never()).postPaymentSwitch(
				eq(payment.getNdrEvent().getShipment().getAwb()),
				any(PaymentSwitchRequest.class),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/messages", payment.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("RESOLVED"));
		mockMvc.perform(post("/api/conversations/{id}/messages", payment.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isConflict());
		verify(tmsClient).postPaymentSwitch(
				eq(payment.getNdrEvent().getShipment().getAwb()),
				eq(new PaymentSwitchRequest("prepaid")),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/messages", rto.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Return my parcel\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CONFIRMATION"));
		verify(tmsClient, never()).postRto(
				eq(rto.getNdrEvent().getShipment().getAwb()),
				any(RtoRequest.class),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/messages", rto.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("RESOLVED"));
		verify(tmsClient).postRto(
				eq(rto.getNdrEvent().getShipment().getAwb()),
				eq(new RtoRequest("Customer requested return")),
				anyString()
		);
	}

	@Test
	void paymentSwitchIsRejectedIfOrderIsNoLongerCodAtConfirmationTime()
			throws Exception {
		ConversationEntity conversation = awaitingCustomerConversation("payment-mode-changed");
		String token = jwtTokenService.issueToken("ops-test").accessToken();

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"I want to pay online\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CONFIRMATION"));

		ShipmentEntity shipment = conversation.getNdrEvent().getShipment();
		shipment.setPaymentMode("PREPAID");
		shipmentRepository.saveAndFlush(shipment);

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("AWAITING_CUSTOMER"));

		verify(tmsClient, never()).postPaymentSwitch(
				eq(shipment.getAwb()),
				any(PaymentSwitchRequest.class),
				anyString()
		);
		var execution = actionExecutionRepository
				.findByConversation_IdOrderByCreatedAtDesc(conversation.getId())
				.get(0);
		assertEquals(ActionStatus.FAILED, execution.getStatus());
	}

	@Test
	void shipmentTimelineCanResolveTimeoutOnlyWithMatchingSuccessEvidence()
			throws Exception {
		ConversationEntity conversation = awaitingConfirmedReattempt("reconciled");
		String token = jwtTokenService.issueToken("ops-test").accessToken();
		LocalDate date = LocalDate.parse(
				new ObjectMapper().readTree(conversation.getPendingActionDetails())
						.path("date").asString()
		);
		JsonNode shipment = new ObjectMapper().readTree(
				"{\"timeline\":[{\"event\":\"reattempt scheduled\","
						+ "\"status\":\"accepted\",\"date\":\"" + date
						+ "\",\"slot\":\"evening\"}]}"
		);
		when(tmsClient.getShipment(conversation.getNdrEvent().getShipment().getAwb()))
				.thenReturn(shipment);
		doThrow(new TmsRequestTimeoutException(
				"TMS write timed out",
				new java.util.concurrent.TimeoutException()
		)).when(tmsClient).postReattempt(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("RESOLVED"));

		var execution = actionExecutionRepository
				.findByConversation_IdOrderByCreatedAtDesc(conversation.getId())
				.get(0);
		assertEquals(ActionStatus.SUCCESS, execution.getStatus());
		verify(tmsClient).getShipment(conversation.getNdrEvent().getShipment().getAwb());
		verify(tmsClient).postReattempt(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);
	}

	private ConversationEntity awaitingCustomerConversation(String suffix) {
		ShipmentEntity shipment = new ShipmentEntity();
		shipment.setAwb("action-flow-awb-" + suffix + "-" + UUID.randomUUID());
		shipment.setPaymentMode("COD");
		shipment = shipmentRepository.saveAndFlush(shipment);

		NdrEventEntity ndrEvent = new NdrEventEntity();
		ndrEvent.setTmsNdrId("action-flow-ndr-" + suffix + "-" + UUID.randomUUID());
		ndrEvent.setShipment(shipment);
		ndrEvent.setStatus("OPEN");
		ndrEvent = ndrEventRepository.saveAndFlush(ndrEvent);

		ConversationEntity conversation = new ConversationEntity();
		conversation.setNdrEvent(ndrEvent);
		conversation.setState(ConversationState.AWAITING_CUSTOMER);
		conversation.setLanguage("en");
		return conversationRepository.saveAndFlush(conversation);
	}

	@Test
	void opsTakeoverBlocksConfirmedActionBeforeTmsWrite() throws Exception {
		ConversationEntity conversation = awaitingConfirmedReattempt("takeover");
		String token = jwtTokenService.issueToken("ops-test").accessToken();
		mockMvc.perform(post("/api/conversations/{id}/takeover", conversation.getId())
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mockMvc.perform(post("/api/conversations/{id}/messages", conversation.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer " + token)
						.content("{\"text\":\"Yes, please\"}"))
				.andExpect(status().isConflict());
		verify(tmsClient, never()).postReattempt(
				eq(conversation.getNdrEvent().getShipment().getAwb()),
				any(ReattemptRequest.class),
				anyString()
		);
	}

	@Test
	void reattemptIsBlockedIfLatestServiceabilityChangesBeforeTmsExecution() {
		String pincode = nextPincode();
		PincodeServiceability serviceability = saveServiceability(pincode, true);
		ShipmentEntity shipment = new ShipmentEntity();
		shipment.setAwb("serviceability-action-awb-" + UUID.randomUUID());
		shipment.setPincode(pincode);
		shipment.setPaymentMode("COD");
		shipment = shipmentRepository.saveAndFlush(shipment);

		NdrEventEntity ndrEvent = new NdrEventEntity();
		ndrEvent.setTmsNdrId("serviceability-action-ndr-" + UUID.randomUUID());
		ndrEvent.setShipment(shipment);
		ndrEvent.setStatus("OPEN");
		ndrEvent = ndrEventRepository.saveAndFlush(ndrEvent);
		Long conversationId = conversationService.startConversation(
				ndrEvent.getTmsNdrId()
		).id();

		conversationMessageService.receiveCustomerMessage(
				conversationId,
				"Please deliver " + validSchedulePhrase() + " morning"
		);
		assertEquals(
				ConversationState.AWAITING_CONFIRMATION,
				conversationRepository.findById(conversationId).orElseThrow().getState()
		);
		conversationMessageService.receiveCustomerMessage(conversationId, "Yes, please");
		assertEquals(
				ConversationState.EXECUTING_ACTION,
				conversationRepository.findById(conversationId).orElseThrow().getState()
		);

		serviceability.setServiceable(false);
		serviceability.setCodAvailable(false);
		serviceability.setPrepaidAvailable(false);
		serviceability.setSource("OPS_MANAGED");
		pincodeServiceabilityRepository.saveAndFlush(serviceability);

		actionExecutionService.executeConfirmedAction(
				conversationId,
				ProposedAction.REATTEMPT
		);

		assertEquals(
				ConversationState.HUMAN_HANDOFF,
				conversationRepository.findById(conversationId).orElseThrow().getState()
		);
		assertEquals(
				ActionStatus.FAILED,
				actionExecutionRepository
						.findByConversation_IdOrderByCreatedAtDesc(conversationId)
						.get(0)
						.getStatus()
		);
		verify(tmsClient, never()).postReattempt(
				anyString(),
				any(ReattemptRequest.class),
				anyString()
		);
	}

	private ConversationEntity awaitingConfirmedReattempt(String suffix) {
		String pincode = nextPincode();
		saveServiceability(pincode, true);
		ShipmentEntity shipment = new ShipmentEntity();
		shipment.setAwb("action-flow-awb-" + suffix + "-" + UUID.randomUUID());
		shipment.setPincode(pincode);
		shipment = shipmentRepository.saveAndFlush(shipment);

		NdrEventEntity ndrEvent = new NdrEventEntity();
		ndrEvent.setTmsNdrId("action-flow-ndr-" + suffix + "-" + UUID.randomUUID());
		ndrEvent.setShipment(shipment);
		ndrEvent.setStatus("OPEN");
		ndrEvent = ndrEventRepository.saveAndFlush(ndrEvent);

		LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
		if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
			date = date.plusDays(1);
		}
		ConversationEntity conversation = new ConversationEntity();
		conversation.setNdrEvent(ndrEvent);
		conversation.setState(ConversationState.AWAITING_CONFIRMATION);
		conversation.setLanguage("en");
		conversation.setPendingAction(ProposedAction.REATTEMPT);
		conversation.setPendingActionDetails(
				"{\"action\":\"REATTEMPT\",\"requestId\":\"" + UUID.randomUUID()
						+ "\",\"date\":\"" + date
						+ "\",\"slot\":\"evening\","
						+ "\"note\":\"Customer-confirmed delivery reattempt\"}"
		);
		return conversationRepository.saveAndFlush(conversation);
	}

	private String validSchedulePhrase() {
		LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
		return date.getDayOfWeek() == DayOfWeek.SUNDAY
				? "day after tomorrow"
				: "tomorrow";
	}

	private PincodeServiceability saveServiceability(String pincode, boolean serviceable) {
		PincodeServiceability record = new PincodeServiceability();
		record.setPincode(pincode);
		record.setCarrierCode("DEMO_COURIER");
		record.setServiceable(serviceable);
		record.setCodAvailable(serviceable);
		record.setPrepaidAvailable(serviceable);
		record.setSource("DEMO_SEED");
		return pincodeServiceabilityRepository.saveAndFlush(record);
	}

	private String nextPincode() {
		return Integer.toString(100_000 + Math.floorMod(UUID.randomUUID().hashCode(), 900_000));
	}
}
