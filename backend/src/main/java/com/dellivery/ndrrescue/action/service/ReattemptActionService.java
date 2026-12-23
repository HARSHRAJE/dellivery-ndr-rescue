package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class ReattemptActionService {

    private static final Set<String> VALID_SLOTS =
            Set.of("morning", "afternoon", "evening");

    private final TmsClient tmsClient;
    private final ReattemptScheduleParser scheduleParser;

    public ReattemptActionService(
            TmsClient tmsClient,
            ReattemptScheduleParser scheduleParser
    ) {
        this.tmsClient = tmsClient;
        this.scheduleParser = scheduleParser;
    }

    public String execute(
            String awb,
            ReattemptRequest request,
            String idempotencyKey
    ) {
        if (awb == null || awb.isBlank()
                || request == null
                || request.date() == null
                || request.slot() == null
                || !VALID_SLOTS.contains(request.slot())) {
            throw new IllegalArgumentException("Invalid reattempt request");
        }

        final LocalDate date;
        try {
            date = LocalDate.parse(request.date());
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Reattempt date must be YYYY-MM-DD", exception);
        }
        if (!scheduleParser.isAllowedDate(date)) {
            throw new IllegalArgumentException(
                    "Reattempt date must be today through three days ahead and not Sunday"
            );
        }
        return tmsClient.postReattempt(awb, request, idempotencyKey);
    }
}
