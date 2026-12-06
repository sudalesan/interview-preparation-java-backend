package com.interviewplatform.exception;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;

/** The single error format returned by every API endpoint. */
public record ApiError(Instant timestamp, int status, String error, String code, String message,
                       String path, List<FieldViolation> fieldErrors) {

    public record FieldViolation(String field, String message) {
    }

    public static ApiError of(HttpStatus status, String code, String message, String path,
                              List<FieldViolation> fieldErrors) {
        return new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), code, message, path,
                fieldErrors == null || fieldErrors.isEmpty() ? null : fieldErrors);
    }
}
