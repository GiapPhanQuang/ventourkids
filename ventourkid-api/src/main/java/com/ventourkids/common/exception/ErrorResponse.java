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
 */
public record ErrorResponse(
        boolean success,
        String code,
        String message,
        int status,
        Instant timestamp) {
    public static ErrorResponse of(String code, String message, HttpStatus status) {
        return new ErrorResponse(false, code, message, status.value(), Instant.now());
    }
}
