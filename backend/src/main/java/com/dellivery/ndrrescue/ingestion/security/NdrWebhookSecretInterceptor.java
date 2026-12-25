package com.dellivery.ndrrescue.ingestion.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class NdrWebhookSecretInterceptor implements HandlerInterceptor {

    private static final String WEBHOOK_PATH_PREFIX = "/api/webhooks/ndr/";

    private final String expectedSecret;

    public NdrWebhookSecretInterceptor(
            @Value("${webhook.ndr.path-secret:}") String expectedSecret
    ) {
        this.expectedSecret = expectedSecret == null ? "" : expectedSecret;
        if (!this.expectedSecret.isBlank() && this.expectedSecret.length() < 32) {
            throw new IllegalArgumentException(
                    "NDR webhook URL secret must be at least 32 characters"
            );
        }
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) throws IOException {
        if (expectedSecret.isBlank()) {
            response.sendError(
                    HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "NDR webhook URL secret is not configured"
            );
            return false;
        }

        String requestPath = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null
                && !contextPath.isEmpty()
                && requestPath.startsWith(contextPath)) {
            requestPath = requestPath.substring(contextPath.length());
        }
        if (!requestPath.startsWith(WEBHOOK_PATH_PREFIX)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return false;
        }

        String providedSecret = requestPath.substring(WEBHOOK_PATH_PREFIX.length());
        if (providedSecret.isEmpty()
                || providedSecret.contains("/")
                || !MessageDigest.isEqual(
                        expectedSecret.getBytes(StandardCharsets.UTF_8),
                        providedSecret.getBytes(StandardCharsets.UTF_8)
                )) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return false;
        }
        return true;
    }
}
