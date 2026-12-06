package com.interviewplatform.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.interviewplatform.exception.UnauthorizedException;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    /** Id of the authenticated user. Every user-owned query must be scoped by this value, never by client input. */
    public static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user.id();
        }
        throw new UnauthorizedException("Authentication is required.");
    }
}
