package com.dellivery.ndrrescue.ops.service;

import com.dellivery.ndrrescue.action.repository.ActionExecutionRepository;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.ai.service.ConversationPiiRedactor;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.enums.MessageSender;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.ops.dto.EvaluatorActionResponse;
import com.dellivery.ndrrescue.ops.dto.EvaluatorConversationResponse;
import com.dellivery.ndrrescue.ops.dto.EvaluatorMessageResponse;
import com.dellivery.ndrrescue.ops.dto.EvaluatorNdrResponse;
import com.dellivery.ndrrescue.ops.dto.OpsPageResponse;
import com.dellivery.ndrrescue.ops.repository.OpsReadRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PublicEvaluatorService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_PUBLIC_MESSAGES = 100;
    private static final String MASKED_CUSTOMER_NAME = "Customer (masked)";
    private static final String MASKED_PHONE_NUMBER = "**********";

    private final OpsReadRepository opsReadRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ActionExecutionRepository actionExecutionRepository;
    private final ConversationPiiRedactor piiRedactor;

    public PublicEvaluatorService(
            OpsReadRepository opsReadRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ActionExecutionRepository actionExecutionRepository,
            ConversationPiiRedactor piiRedactor
    ) {
        this.opsReadRepository = opsReadRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.actionExecutionRepository = actionExecutionRepository;
        this.piiRedactor = piiRedactor;
    }

    @Transactional(readOnly = true)
    public OpsPageResponse<EvaluatorNdrResponse> listNdrs(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "page must be non-negative and size must be between 1 and 100"
            );
        }

        var result = opsReadRepository.findEvaluatorNdrs(PageRequest.of(page, size));
        return OpsPageResponse.from(result.map(ndr -> new EvaluatorNdrResponse(
                ndr.getNdrId(),
                MASKED_CUSTOMER_NAME,
                MASKED_PHONE_NUMBER,
                ndr.getReason(),
                ndr.getAttemptNo(),
                ndr.getStatus(),
                ndr.getConversationState() == null
                        ? null
                        : ndr.getConversationState().name()
        )));
    }

    @Transactional(readOnly = true)
    public EvaluatorConversationResponse getConversation(String ndrId) {
        ConversationEntity conversation = conversationRepository
                .findByNdrEvent_TmsNdrId(ndrId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation not found"
                ));

        var descendingMessages = messageRepository
                .findByConversation_IdOrderByCreatedAtDescIdDesc(
                        conversation.getId(),
                        Pageable.ofSize(MAX_PUBLIC_MESSAGES)
                );
        var messages = new ArrayList<>(descendingMessages);
        Collections.reverse(messages);

        var shipment = conversation.getNdrEvent().getShipment();
        String customerName = shipment.getCustomerName();
        List<String> protectedValues = Stream.of(
                        customerName,
                        shipment.getCustomerPhone(),
                        shipment.getAddressLine1(),
                        shipment.getCity(),
                        shipment.getPincode(),
                        shipment.getAwb()
                )
                .filter(value -> value != null && value.trim().length() >= 4)
                .toList();
        boolean addressUpdatePending =
                conversation.getPendingAction() == ProposedAction.UPDATE_ADDRESS;

        var publicMessages = messages.stream()
                .filter(message -> message.getSender() != MessageSender.SYSTEM)
                .map(message -> new EvaluatorMessageResponse(
                        message.getSender().name(),
                        redactMessage(
                                message.getContent(),
                                addressUpdatePending,
                                customerName,
                                protectedValues
                        ),
                        message.getCreatedAt()
                ))
                .toList();
        var publicActions = actionExecutionRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(conversation.getId())
                .stream()
                .map(action -> new EvaluatorActionResponse(
                        action.getActionType().name(),
                        action.getStatus().name(),
                        action.getCreatedAt()
                ))
                .toList();

        return new EvaluatorConversationResponse(
                conversation.getNdrEvent().getTmsNdrId(),
                conversation.getState().name(),
                conversation.getLanguage(),
                conversation.isHumanTakeover(),
                publicMessages,
                publicActions
        );
    }

    private String redactMessage(
            String text,
            boolean addressUpdatePending,
            String customerName,
            List<String> protectedValues
    ) {
        String redacted = piiRedactor.redact(text, addressUpdatePending, customerName);
        if (redacted == null || redacted.isBlank()) {
            return redacted;
        }
        for (String value : protectedValues) {
            redacted = Pattern.compile(Pattern.quote(value), Pattern.CASE_INSENSITIVE)
                    .matcher(redacted)
                    .replaceAll("[PRIVATE DATA]");
        }
        return redacted;
    }
}
