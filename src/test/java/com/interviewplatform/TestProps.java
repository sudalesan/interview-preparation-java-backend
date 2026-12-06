package com.interviewplatform;

import java.util.List;

import com.interviewplatform.config.AppProperties;

/** Builds AppProperties for unit tests without starting Spring. */
public final class TestProps {

    public static final String SECRET = "unit-test-secret-unit-test-secret-unit-test-secret";

    private TestProps() {
    }

    public static AppProperties props() {
        return props(SECRET, 900, 3600, 10, 100);
    }

    public static AppProperties props(String secret, long accessSeconds, long refreshSeconds, int authLimit, int apiLimit) {
        return new AppProperties(new AppProperties.Jwt(secret, accessSeconds, refreshSeconds), "http://localhost:5173",
                "http://localhost:8080", List.of("http://localhost:5173"), "./uploads", "UTC",
                new AppProperties.Cookie(false), new AppProperties.RateLimit(authLimit, apiLimit),
                new AppProperties.Mail(false));
    }
}
