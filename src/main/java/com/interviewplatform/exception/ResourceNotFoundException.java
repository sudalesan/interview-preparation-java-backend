package com.interviewplatform.exception;

/** Thrown when a resource does not exist or is not visible to the caller (404). */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
