package com.ventourkids.features.incident.entity;

/**
 * Type of evidence attached to an incident report (UC-INC-02, BR-59).
 */
public enum EvidenceType {
    /** Photo evidence (JPEG, PNG). */
    IMAGE,
    /** Video evidence. */
    VIDEO,
    /** Text note added as supplementary context. */
    NOTE,
    /** Snapshot of tracker telemetry at time of incident. */
    TRACKER_SNAPSHOT,
    /** Snapshot of attendance/headcount records at time of incident. */
    ATTENDANCE_SNAPSHOT,
    /** Other document (PDF, etc.). */
    DOCUMENT
}
