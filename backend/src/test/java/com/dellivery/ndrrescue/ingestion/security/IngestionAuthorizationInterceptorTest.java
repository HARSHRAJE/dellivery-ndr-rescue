package com.dellivery.ndrrescue.ingestion.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class IngestionAuthorizationInterceptorTest {

    @Test
    void rejectsRequestsWhenNoTokenIsConfigured() throws Exception {
        IngestionAuthorizationInterceptor interceptor =
                new IngestionAuthorizationInterceptor("");

        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean allowed = interceptor.preHandle(
                new MockHttpServletRequest(),
                response,
                new Object()
        );

        assertFalse(allowed);
        assertEquals(503, response.getStatus());
    }

    @Test
    void acceptsOnlyTheConfiguredBearerToken() throws Exception {
        IngestionAuthorizationInterceptor interceptor =
                new IngestionAuthorizationInterceptor("operator-token");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer operator-token");

        boolean allowed = interceptor.preHandle(
                request,
                new MockHttpServletResponse(),
                new Object()
        );

        assertTrue(allowed);
    }

    @Test
    void rejectsAnInvalidBearerToken() throws Exception {
        IngestionAuthorizationInterceptor interceptor =
                new IngestionAuthorizationInterceptor("operator-token");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer wrong-token");

        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(401, response.getStatus());
    }
}
