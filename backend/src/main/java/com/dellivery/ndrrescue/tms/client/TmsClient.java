package com.dellivery.ndrrescue.tms.client;

import com.dellivery.ndrrescue.ingestion.dto.TmsNdrPage;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.function.Supplier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.JsonNode;

@Component
public class TmsClient {

    private static final int MAX_ATTEMPTS = 3;
    private static final long MAX_RETRY_AFTER_SECONDS = 30;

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
