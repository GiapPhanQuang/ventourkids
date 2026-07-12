package com.ventourkids.features.roster.dto;

/**
 * PII-safe validation error for one import row.
 *
 * @param rowNumber original spreadsheet row number
 * @param field     logical field name that failed
 * @param code      stable roster error code
 * @param message   short safe error message without user-entered PII
 */
public record RosterRowError(int rowNumber, String field, RosterErrorCode code, String message) {
}
