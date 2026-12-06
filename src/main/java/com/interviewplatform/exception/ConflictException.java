package com.interviewplatform.exception;

/** Thrown when the request conflicts with the current state, for example a duplicate (409). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
