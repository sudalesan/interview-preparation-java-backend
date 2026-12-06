package com.interviewplatform.exception;

/** Thrown for failed authentication, expired or reused tokens (401). */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
