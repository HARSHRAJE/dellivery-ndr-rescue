package com.dellivery.ndrrescue.config.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class BearerTokenValidator {

    private static final String BEARER_SCHEME = "Bearer";

    private BearerTokenValidator() {
    }

    public static boolean matches(String expectedToken, String authorization) {
        if (expectedToken == null || expectedToken.isBlank() || authorization == null) {
            return false;
        }

        int separator = authorization.indexOf(' ');
        if (separator <= 0
                || !BEARER_SCHEME.equalsIgnoreCase(authorization.substring(0, separator))) {
            return false;
        }

        String providedToken = authorization.substring(separator + 1).trim();
        return !providedToken.isEmpty()
                && MessageDigest.isEqual(
                        expectedToken.getBytes(StandardCharsets.UTF_8),
                        providedToken.getBytes(StandardCharsets.UTF_8)
                );
    }
}
