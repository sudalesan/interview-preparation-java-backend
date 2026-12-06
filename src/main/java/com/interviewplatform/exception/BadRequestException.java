package com.interviewplatform.exception;

/** Thrown for invalid requests that pass bean validation but break a business rule (400). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
