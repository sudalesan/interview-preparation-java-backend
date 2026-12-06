package com.interviewplatform.security;

/** The principal placed in the SecurityContext after a valid access token. */
public record AuthenticatedUser(Long id, String email) {
}
