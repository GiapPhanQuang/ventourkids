package com.ventourkids.features.roster.entity;

/**
 * Represents the lifecycle state of a roster import batch.
 */
public enum RosterImportStatus {
    STARTED,
    SUCCESS,
    PARTIAL_SUCCESS,
    FAILED,
    REJECTED,
    ANONYMIZED
}
