package com.ventourkids.common.api;

import java.time.Instant;

/**
 * A generic API response wrapper that encapsulates the response structure for
 * API endpoints.
 *
 * @param <T> The type of the data being returned in the response.
 */
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        Instant timestamp) {
    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, Instant.now());
    }

    public static ApiResponse<Void> success(String message) {
        return new ApiResponse<>(true, message, null, Instant.now());
    }

    public static ApiResponse<Void> error(String message) {
        return new ApiResponse<>(false, message, null, Instant.now());
    }
}
