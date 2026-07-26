package com.ventourkids.features.incident.entity;

/**
 * Severity level of an incident (UC-INC-01, BR-101, BR-102).
 *
 * <p>CRITICAL is reserved for LOST_STUDENT emergencies (UC-EMG-01) and
 * incidents that have auto-escalated after the configured acknowledgement
 * timeout (BR-102).</p>
 *
 * <p>Severity can only increase during an incident lifecycle — never decrease
 * except when a Tour Manager explicitly revises it with a documented reason.</p>
 */
public enum IncidentSeverity {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
