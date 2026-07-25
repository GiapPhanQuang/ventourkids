package com.ventourkids.features.incident.entity;

/**
 * Classifies the nature of an incident (UC-INC-01, BR-58).
 *
 * <p>LOST_STUDENT is the highest-priority type and triggers the UC-EMG-01
 * emergency escalation path with CRITICAL notification.</p>
 */
public enum IncidentType {
    /** Medical issue, injury or illness during the tour. */
    MEDICAL,
    /** Behavioral or disciplinary issue involving a student or staff. */
    BEHAVIORAL,
    /** Physical injury that does not fall strictly under MEDICAL. */
    INJURY,
    /**
     * Student cannot be located at a checkpoint — triggers EMG-01 missing
     * student escalation with auto-attach of last tracker + attendance data.
     */
    LOST_STUDENT,
    /** Vehicle or transport delay affecting the tour schedule. */
    DELAY,
    /** Equipment or property damage. */
    PROPERTY_DAMAGE,
    /** Any incident not covered by the types above. */
    OTHER
}
