package com.interviewplatform.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the "app.*" configuration (loaded from application.yml and the .env file). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, String frontendUrl, String backendUrl, List<String> corsAllowedOrigins,
                            String storageLocation, String timezone, Cookie cookie, RateLimit rateLimit, Mail mail) {

    public record Jwt(String secret, long accessExpiration, long refreshExpiration) {
    }

    public record Cookie(boolean secure) {
    }

    public record RateLimit(int authPerMinute, int apiPerMinute) {
    }

    public record Mail(boolean logResetLinks) {
    }
}
