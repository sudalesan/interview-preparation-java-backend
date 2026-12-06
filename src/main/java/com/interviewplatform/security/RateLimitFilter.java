package com.interviewplatform.security;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewplatform.config.AppProperties;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Fixed-window, per-IP rate limiting held in memory. Authentication endpoints (login, register, refresh and
 * password reset) have a strict limit to slow down brute force and credential stuffing; every other API call has a
 * generous limit. For several application instances replace this with a shared store (for example Redis).
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final Set<String> AUTH_PATHS = Set.of("/api/auth/login", "/api/auth/register",
            "/api/auth/refresh", "/api/auth/forgot-password", "/api/auth/reset-password");

    private static final class Window {
        final long start;
        final AtomicInteger count = new AtomicInteger();

        Window(long start) {
            this.start = start;
        }
    }

    private final int authLimit;
    private final int apiLimit;
    private final ObjectMapper mapper;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties.RateLimit limits, ObjectMapper mapper) {
        this.authLimit = limits.authPerMinute();
        this.apiLimit = limits.apiPerMinute();
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || "OPTIONS".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean auth = AUTH_PATHS.contains(request.getRequestURI());
        int limit = auth ? authLimit : apiLimit;
        String key = (auth ? "auth:" : "api:") + request.getRemoteAddr();
        long now = System.currentTimeMillis();
        Window window = windows.compute(key, (k, old) -> old == null || now - old.start >= WINDOW_MS ? new Window(now) : old);
        int used = window.count.incrementAndGet();
        if (windows.size() > 20_000) {
            windows.entrySet().removeIf(e -> now - e.getValue().start >= WINDOW_MS);
        }
        if (used > limit) {
            long retryAfter = Math.max(1, (WINDOW_MS - (now - window.start) + 999) / 1000);
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            JsonErrors.write(mapper, request, response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many requests. Please wait and try again.");
            return;
        }
        chain.doFilter(request, response);
    }
}
