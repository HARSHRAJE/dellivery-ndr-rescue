package com.dellivery.ndrrescue.ops.service;

import com.dellivery.ndrrescue.action.service.ActionExecutionService;
import com.dellivery.ndrrescue.conversation.dto.ConversationMessageResponse;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.repository.ConversationRepository;
import com.dellivery.ndrrescue.conversation.repository.MessageRepository;
import com.dellivery.ndrrescue.conversation.service.ConversationNotFoundException;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.ops.dto.OpsConversationDetailResponse;
import com.dellivery.ndrrescue.ops.dto.OpsConversationSummaryResponse;
import com.dellivery.ndrrescue.ops.dto.OpsPageResponse;
import com.dellivery.ndrrescue.ops.repository.OpsReadRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OpsConversationService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final LocalDateTime EARLIEST_CREATED_AT =
            LocalDateTime.of(1, 1, 1, 0, 0);
    private static final LocalDateTime LATEST_CREATED_AT =
            LocalDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_000);

    private final OpsReadRepository opsReadRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ActionExecutionService actionExecutionService;
    private final ConversationService conversationService;

    public OpsConversationService(
            OpsReadRepository opsReadRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ActionExecutionService actionExecutionService,
            ConversationService conversationService
    ) {
        this.opsReadRepository = opsReadRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.actionExecutionService = actionExecutionService;
        this.conversationService = conversationService;
    }

    @Transactional(readOnly = true)
    public OpsPageResponse<OpsConversationSummaryResponse> list(
            ConversationState state,
            String language,
            Boolean humanTakeover,
            String reason,
            String awb,
            LocalDate createdFrom,
            LocalDate createdTo,
            int page,
            int size
    ) {
        validatePage(page, size);
        if (createdFrom != null && createdTo != null && createdFrom.isAfter(createdTo)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "createdFrom must not be after createdTo"
            );
        }
        LocalDateTime createdFromTime = createdFrom == null
                ? EARLIEST_CREATED_AT
                : createdFrom.atStartOfDay();
        final LocalDateTime createdToExclusive;
        try {
            createdToExclusive = createdTo == null
                    ? LATEST_CREATED_AT
                    : createdTo.plusDays(1).atStartOfDay();
        } catch (java.time.DateTimeException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "createdTo is outside the supported date range",
                    exception
            );
        }

        var result = opsReadRepository.findConversations(
                state,
                normalizeLower(language),
                humanTakeover,
                normalizeUpper(reason),
                normalizePattern(awb),
                createdFromTime,
                createdToExclusive,
                PageRequest.of(page, size)
        );
        return OpsPageResponse.from(result.map(conversation ->
                new OpsConversationSummaryResponse(
                        conversation.getConversationId(),
                        conversation.getAwb(),
                        conversation.getCustomerName(),
                        conversation.getReason(),
                        conversation.getLanguage(),
                        conversation.getState().name(),
                        conversation.getHumanTakeover(),
                        conversation.getLastMessage(),
                        conversation.getCreatedAt(),
                        conversation.getUpdatedAt()
                )));
    }

    @Transactional(readOnly = true)
    public OpsConversationDetailResponse getDetail(Long conversationId) {
        ConversationEntity conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(
                        "Conversation not found"
                ));
        var messages = messageRepository
                .findByConversation_IdOrderByCreatedAtAscIdAsc(conversationId)
                .stream()
                .map(message -> new ConversationMessageResponse(
                        message.getId(),
                        message.getSender().name(),
                        message.getContent(),
                        message.getCreatedAt()
                ))
                .toList();
        var actions = actionExecutionService
                .getConversationActionTimeline(conversationId)
                .actions();
        return new OpsConversationDetailResponse(
                conversation.getId(),
                conversation.getNdrEvent().getTmsNdrId(),
                conversation.getNdrEvent().getShipment().getAwb(),
                conversation.getState().name(),
                conversation.getLanguage(),
                conversation.isHumanTakeover(),
                messages,
                actions
        );
    }

    public void takeOver(Long conversationId) {
        conversationService.takeOverConversation(conversationId);
    }

    public void resume(Long conversationId) {
        conversationService.resumeConversation(conversationId);
    }

    public void reply(Long conversationId, String text) {
        conversationService.sendOpsMessage(conversationId, text);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "page must be non-negative and size must be between 1 and 100"
            );
        }
    }

    private String normalizeUpper(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeLower(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizePattern(String value) {
        String normalized = normalizeLower(value);
        return normalized == null ? null : "%" + normalized + "%";
    }
}
