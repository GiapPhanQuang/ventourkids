package com.ventourkids.features.roster.entity;

/**
 * PII-safe audit action types emitted by roster workflows.
 */
public enum RosterAuditAction {
    IMPORT_STARTED,
    IMPORT_COMPLETED,
    IMPORT_FAILED,
    IMPORT_DENIED,
    ROSTER_ANONYMIZED,
    ROSTER_DELETED
}
