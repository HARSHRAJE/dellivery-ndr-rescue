package com.dellivery.ndrrescue.ingestion.security;

import com.dellivery.ndrrescue.config.security.BearerTokenValidator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class IngestionAuthorizationInterceptor implements HandlerInterceptor {

    private final String apiToken;

    public IngestionAuthorizationInterceptor(
            @Value("${ingestion.api-token:}") String apiToken
    ) {
        this.apiToken = apiToken;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) throws IOException {
        if (apiToken.isBlank()) {
            response.sendError(
                    HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "Ingestion API token is not configured"
            );
            return false;
        }

        String authorization = request.getHeader("Authorization");
        if (!BearerTokenValidator.matches(apiToken, authorization)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Bearer token required");
            return false;
        }
        return true;
    }
}
