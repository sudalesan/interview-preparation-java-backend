package com.interviewplatform.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

class CsrfHeaderFilterTest {

    private final CsrfHeaderFilter filter = new CsrfHeaderFilter(new ObjectMapper().findAndRegisterModules());

    private MockHttpServletResponse call(String method, String uri, String header) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        if (header != null) {
            request.addHeader("X-Requested-With", header);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void refreshWithoutCustomHeaderIsRejected() throws Exception {
        MockHttpServletResponse response = call("POST", "/api/auth/refresh", null);
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("CSRF_REJECTED");
    }

    @Test
    void logoutWithoutCustomHeaderIsRejected() throws Exception {
        assertThat(call("POST", "/api/auth/logout", " ").getStatus()).isEqualTo(403);
    }

    @Test
    void refreshWithCustomHeaderPasses() throws Exception {
        assertThat(call("POST", "/api/auth/refresh", "XMLHttpRequest").getStatus()).isEqualTo(200);
    }

    @Test
    void otherEndpointsAreNotAffected() throws Exception {
        assertThat(call("POST", "/api/interviews", null).getStatus()).isEqualTo(200);
        assertThat(call("GET", "/api/auth/refresh", null).getStatus()).isEqualTo(200);
    }
}
