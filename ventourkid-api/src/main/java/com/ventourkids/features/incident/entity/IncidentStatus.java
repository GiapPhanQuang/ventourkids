package com.ventourkids.features.incident.entity;

/**
 * Lifecycle status of an incident report (UC-INC-01 → UC-INC-05, BR-58).
 *
 * <p>Valid transitions:
 * <pre>
 *   OPEN ──► ACKNOWLEDGED ──► ESCALATED ──► RESOLVED ──► CLOSED
 *    │                                          ▲
 *    └──────────────────────────────────────────┘  (direct resolve if low severity)
 * </pre>
 * Records are never deleted (BR-58) — only moved to CLOSED after post-tour archival.</p>
 */
public enum IncidentStatus {
    /** Incident reported but not yet acknowledged by Tour Manager. */
    OPEN,
    /** Tour Manager has acknowledged the incident (UC-INC-03). */
    ACKNOWLEDGED,
    /** Incident severity has been escalated (UC-INC-04 or auto-timer BR-102). */
    ESCALATED,
    /** Incident closed with resolution note (UC-INC-05). */
    RESOLVED,
    /** Archived after tour closure post-processing (FR-23). */
    CLOSED
}
