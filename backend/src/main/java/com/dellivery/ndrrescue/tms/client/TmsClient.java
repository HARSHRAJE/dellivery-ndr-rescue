package com.dellivery.ndrrescue.tms.client;

import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.PaymentSwitchRequest;
import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.action.dto.RtoRequest;
import com.dellivery.ndrrescue.ingestion.dto.TmsNdrPage;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.JsonNode;

@Component
public class TmsClient {

    private static final int MAX_ATTEMPTS = 3;
    private static final long MAX_RETRY_AFTER_SECONDS = 30;
    private static final Duration WRITE_TIMEOUT = Duration.ofSeconds(10);

    private final WebClient tmsWebClient;

    public TmsClient(WebClient tmsWebClient) {
        this.tmsWebClient = tmsWebClient;
    }

    public JsonNode getNdrs(String status, int page, int perPage) {
        return withRetries(() -> tmsWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/ndr")
                        .queryParam("status", status)
                        .queryParam("page", page)
                        .queryParam("per_page", perPage)
                        .build())
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block());
    }

    public TmsNdrPage getNdrsPage(int page, int perPage) {
        return withRetries(() -> tmsWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/ndr")
                        .queryParam("status", "open")
                        .queryParam("page", page)
                        .queryParam("per_page", perPage)
                        .build())
                .retrieve()
                .bodyToMono(TmsNdrPage.class)
                .block());
    }

    public JsonNode getShipment(String awb) {
        return withRetries(() -> tmsWebClient.get()
                .uri("/v1/shipments/{awb}", awb)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block());
    }

    public JsonNode getPincodeServiceability(String pincode) {
        if (pincode == null || !pincode.matches("\\d{6}")) {
            throw new IllegalArgumentException("A valid six-digit pincode is required");
        }
        return withRetries(() -> tmsWebClient.get()
                .uri("/v1/pincodes/{pincode}", pincode)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block());
    }

    public String postReattempt(
            String awb,
            ReattemptRequest request,
            String idempotencyKey
    ) {
        return postWrite(
                "/v1/shipments/{awb}/reattempt",
                awb,
                request,
                idempotencyKey
        );
    }

    public String postAddressCorrection(
            String awb,
            AddressCorrectionRequest request,
            String idempotencyKey
    ) {
        return postWrite(
                "/v1/shipments/{awb}/address",
                awb,
                request,
                idempotencyKey
        );
    }

    public String postPaymentSwitch(
            String awb,
            PaymentSwitchRequest request,
            String idempotencyKey
    ) {
        return postWrite(
                "/v1/shipments/{awb}/payment-mode",
                awb,
                request,
                idempotencyKey
        );
    }

    public String postRto(
            String awb,
            RtoRequest request,
            String idempotencyKey
    ) {
        return postWrite(
                "/v1/shipments/{awb}/rto",
                awb,
                request,
                idempotencyKey
        );
    }

    private String postWrite(
            String path,
            String awb,
            Object request,
            String idempotencyKey
    ) {
        if (awb == null || awb.isBlank()) {
            throw new IllegalArgumentException("AWB is required for a TMS write");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key is required for a TMS write");
        }
        if (request == null) {
            throw new IllegalArgumentException("TMS request body is required");
        }
        return withWriteRetries(() -> tmsWebClient.post()
                .uri(path, awb)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(String.class)
                .defaultIfEmpty("")
                .timeout(WRITE_TIMEOUT)
                .onErrorMap(
                        TimeoutException.class,
                        exception -> new TmsRequestTimeoutException(
                                "TMS write timed out",
                                exception
                        )
                )
                .block());
    }

    private <T> T withWriteRetries(Supplier<T> request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return request.get();
            } catch (WebClientResponseException exception) {
                if (attempt >= MAX_ATTEMPTS || !isRetryable(exception)) {
                    throw exception;
                }
                pause(exception.getStatusCode().value() == 429
                        ? retryAfter(exception, attempt)
                        : backoff(attempt));
            }
        }
    }

    private <T> T withRetries(Supplier<T> request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return request.get();
            } catch (WebClientResponseException exception) {
                if (attempt >= MAX_ATTEMPTS || !isRetryable(exception)) {
                    throw exception;
                }
                pause(exception.getStatusCode().value() == 429
                        ? retryAfter(exception, attempt)
                        : backoff(attempt));
            } catch (WebClientRequestException exception) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw exception;
                }
                pause(backoff(attempt));
            }
        }
    }

    private boolean isRetryable(WebClientResponseException exception) {
        int status = exception.getStatusCode().value();
        return status == 429 || status >= 500;
    }

    private Duration retryAfter(WebClientResponseException exception, int attempt) {
        String retryAfter = exception.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        if (retryAfter == null || retryAfter.isBlank()) {
            return backoff(attempt);
        }

        try {
            long seconds = Long.parseLong(retryAfter);
            return Duration.ofSeconds(Math.min(Math.max(seconds, 0), MAX_RETRY_AFTER_SECONDS));
        } catch (NumberFormatException ignored) {
            try {
                Instant retryAt = ZonedDateTime.parse(
                        retryAfter,
                        DateTimeFormatter.RFC_1123_DATE_TIME
                ).toInstant();
                Duration delay = Duration.between(Instant.now(), retryAt);
                if (delay.isNegative()) {
                    return Duration.ZERO;
                }
                return delay.compareTo(Duration.ofSeconds(MAX_RETRY_AFTER_SECONDS)) > 0
                        ? Duration.ofSeconds(MAX_RETRY_AFTER_SECONDS)
                        : delay;
            } catch (DateTimeParseException invalidDate) {
                return backoff(attempt);
            }
        }
    }

    private Duration backoff(int attempt) {
        return Duration.ofMillis(500L * (1L << (attempt - 1)));
    }

    private void pause(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to retry the TMS request", exception);
        }
    }
}
