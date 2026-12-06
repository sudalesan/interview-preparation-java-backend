package com.interviewplatform.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewplatform.config.AppProperties;

class RateLimitFilterTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    private MockHttpServletResponse call(RateLimitFilter filter, String method, String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void authEndpointsAreLimitedPerIp() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new AppProperties.RateLimit(3, 100), mapper);
        for (int i = 0; i < 3; i++) {
            assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse blocked = call(filter, "POST", "/api/auth/login", "10.0.0.1");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotNull();
        assertThat(blocked.getContentAsString()).contains("RATE_LIMITED");
    }

    @Test
    void otherIpsAreNotAffected() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new AppProperties.RateLimit(1, 100), mapper);
        call(filter, "POST", "/api/auth/login", "10.0.0.1");
        assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void generalApiHasItsOwnHigherLimit() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new AppProperties.RateLimit(1, 3), mapper);
        call(filter, "POST", "/api/auth/login", "10.0.0.1");
        for (int i = 0; i < 3; i++) {
            assertThat(call(filter, "GET", "/api/interviews", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        assertThat(call(filter, "GET", "/api/interviews", "10.0.0.1").getStatus()).isEqualTo(429);
    }

    @Test
    void nonApiPathsAndPreflightRequestsAreIgnored() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new AppProperties.RateLimit(1, 1), mapper);
        for (int i = 0; i < 5; i++) {
            assertThat(call(filter, "GET", "/actuator/health", "10.0.0.1").getStatus()).isEqualTo(200);
            assertThat(call(filter, "OPTIONS", "/api/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        }
    }
}
