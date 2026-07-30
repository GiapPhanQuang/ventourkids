package com.ventourkids.common.exception;

import org.springframework.http.HttpStatus;

import java.time.Instant;

/**
 * A record representing an error response structure for API endpoints.
 *
 * @param success   Indicates whether the operation was successful (always false
 *                  for errors).
 * @param code      The error code associated with the error.
 * @param message   A descriptive message providing details about the error.
 * @param status    The original HTTP status represented in the response body.
 * @param timestamp The timestamp indicating when the error occurred.
 * @param details   Optional structured payload (e.g. duplicate school match).
 */
public record ErrorResponse(
        boolean success,
        String code,
        String message,
        int status,
        Instant timestamp,
        Object details) {
    public static ErrorResponse of(String code, String message, HttpStatus status) {
        return of(code, message, status, null);
    }

    public static ErrorResponse of(String code, String message, HttpStatus status, Object details) {
        return new ErrorResponse(false, code, message, status.value(), Instant.now(), details);
    }
}
