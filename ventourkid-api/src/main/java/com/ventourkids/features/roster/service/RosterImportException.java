package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import org.springframework.http.HttpStatus;

/**
 * Exception carrying a PII-safe roster import response for controller error responses.
 */
public class RosterImportException extends RuntimeException {
    private final HttpStatus status;
    private final RosterImportResponse response;

    /**
     * Creates a roster import exception.
     *
     * @param message  safe error message
     * @param status   HTTP status to return
     * @param response PII-safe import response
     */
    public RosterImportException(String message, HttpStatus status, RosterImportResponse response) {
        super(message);
        this.status = status;
        this.response = response;
    }

    /**
     * Returns the HTTP status for the failed import.
     *
     * @return HTTP status
     */
    public HttpStatus getStatus() {
        return status;
    }

    /**
     * Returns the PII-safe import response.
     *
     * @return import response
     */
    public RosterImportResponse getResponse() {
        return response;
    }
}
