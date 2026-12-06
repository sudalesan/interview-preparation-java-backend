package com.interviewplatform.security;

import java.time.Duration;
import java.util.Optional;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.interviewplatform.config.AppProperties;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/** Builds the refresh-token cookie: HttpOnly, SameSite=Strict, limited to /api/auth, Secure in production. */
@Component
public class RefreshTokenCookies {

    public static final String NAME = "refresh_token";
    private static final String PATH = "/api/auth";

    private final boolean secure;

    public RefreshTokenCookies(AppProperties props) {
        this.secure = props.cookie().secure();
    }

    public ResponseCookie create(String value, long maxAgeSeconds) {
        return ResponseCookie.from(NAME, value).httpOnly(true).secure(secure).sameSite("Strict")
                .path(PATH).maxAge(Duration.ofSeconds(maxAgeSeconds)).build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(NAME, "").httpOnly(true).secure(secure).sameSite("Strict")
                .path(PATH).maxAge(Duration.ZERO).build();
    }

    public Optional<String> read(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return Optional.empty();
        }
        for (Cookie c : request.getCookies()) {
            if (NAME.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                return Optional.of(c.getValue());
            }
        }
        return Optional.empty();
    }
}
