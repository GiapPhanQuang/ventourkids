package com.ventourkids.common.exception;

import java.time.Instant;

/**
 * A record representing an error response structure for API endpoints.
 *
 * @param success   Indicates whether the operation was successful (always false
 *                  for errors).
 * @param code      The error code associated with the error.
 * @param message   A descriptive message providing details about the error.
 * @param timestamp The timestamp indicating when the error occurred.
 */
public record ErrorResponse(
        boolean success,
        String code,
        String message,
        Instant timestamp) {
    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(false, code, message, Instant.now());
    }
}
