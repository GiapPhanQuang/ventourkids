package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Roster template validation error with structured missing header details.
 */
public class RosterTemplateException extends AppException {
    private final List<String> missingHeaders;

    public RosterTemplateException(String code, String message, HttpStatus status, List<String> missingHeaders) {
        super(code, message, status);
        this.missingHeaders = List.copyOf(missingHeaders);
    }

    public List<String> getMissingHeaders() {
        return missingHeaders;
    }
}
