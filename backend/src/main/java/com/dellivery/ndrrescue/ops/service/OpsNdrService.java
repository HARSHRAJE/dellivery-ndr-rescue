package com.dellivery.ndrrescue.ops.service;

import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.ops.dto.OpsNdrResponse;
import com.dellivery.ndrrescue.ops.dto.OpsPageResponse;
import com.dellivery.ndrrescue.ops.repository.OpsReadRepository;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OpsNdrService {

    private static final int MAX_PAGE_SIZE = 100;

    private final OpsReadRepository opsReadRepository;

    public OpsNdrService(OpsReadRepository opsReadRepository) {
        this.opsReadRepository = opsReadRepository;
    }

    @Transactional(readOnly = true)
    public OpsPageResponse<OpsNdrResponse> list(
            String status,
            String reason,
            String paymentMode,
            String city,
            String awb,
            ConversationState conversationState,
            int page,
            int size
    ) {
        validatePage(page, size);
        var result = opsReadRepository.findNdrs(
                normalizeUpper(status),
                normalizeUpper(reason),
                normalizeUpper(paymentMode),
                normalizeLower(city),
                normalizePattern(awb),
                conversationState,
                PageRequest.of(page, size)
        );
        return OpsPageResponse.from(result.map(ndr -> new OpsNdrResponse(
                ndr.getNdrId(),
                ndr.getAwb(),
                ndr.getCustomerName(),
                ndr.getReason(),
                ndr.getPaymentMode(),
                ndr.getStatus(),
                ndr.getCity(),
                ndr.getConversationState() == null
                        ? null
                        : ndr.getConversationState().name(),
                ndr.getConversationId()
        )));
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
