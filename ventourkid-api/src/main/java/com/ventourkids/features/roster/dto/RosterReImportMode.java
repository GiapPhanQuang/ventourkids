package com.ventourkids.features.roster.dto;

/**
 * Defines how roster import handles rows that already exist in a booking.
 */
public enum RosterReImportMode {
    REPLACE,
    SKIP_EXISTING,
    UPDATE_EXISTING
}
