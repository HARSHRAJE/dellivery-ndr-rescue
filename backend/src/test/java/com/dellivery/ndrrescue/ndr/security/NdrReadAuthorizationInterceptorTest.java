package com.dellivery.ndrrescue.ndr.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class NdrReadAuthorizationInterceptorTest {

    @Test
    void rejectsRequestsWhenNoReadTokenIsConfigured() throws Exception {
        NdrReadAuthorizationInterceptor interceptor =
                new NdrReadAuthorizationInterceptor("");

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
    void acceptsReadTokenAndRejectsIngestionToken() throws Exception {
        NdrReadAuthorizationInterceptor interceptor =
                new NdrReadAuthorizationInterceptor("read-only-token");
        MockHttpServletRequest allowedRequest = new MockHttpServletRequest();
        allowedRequest.addHeader("Authorization", "Bearer read-only-token");

        assertTrue(interceptor.preHandle(
                allowedRequest,
                new MockHttpServletResponse(),
                new Object()
        ));

        MockHttpServletRequest deniedRequest = new MockHttpServletRequest();
        deniedRequest.addHeader("Authorization", "Bearer ingestion-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(deniedRequest, response, new Object()));
        assertEquals(401, response.getStatus());
    }
}
