package com.interviewplatform.security;

import java.io.IOException;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * CSRF defence for the only endpoints that authenticate with a cookie (refresh and logout).
 * All other endpoints use the Authorization header, which browsers never attach automatically, so they are not
 * CSRF-prone. A cross-site form cannot set a custom header, and the refresh cookie is also SameSite=Strict.
 */
public class CsrfHeaderFilter extends OncePerRequestFilter {

    private static final Set<String> COOKIE_PATHS = Set.of("/api/auth/refresh", "/api/auth/logout");
    private static final Set<String> UNSAFE = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final ObjectMapper mapper;

    public CsrfHeaderFilter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !UNSAFE.contains(request.getMethod()) || !COOKIE_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("X-Requested-With");
        if (header == null || header.isBlank()) {
            JsonErrors.write(mapper, request, response, HttpStatus.FORBIDDEN, "CSRF_REJECTED",
                    "Missing required X-Requested-With header.");
            return;
        }
        chain.doFilter(request, response);
    }
}
