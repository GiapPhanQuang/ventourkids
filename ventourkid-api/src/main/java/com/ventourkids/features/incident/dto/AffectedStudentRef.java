package com.ventourkids.features.incident.dto;

import java.util.UUID;

/**
 * Affected student on an incident detail payload (id + display name for UI).
 */
public record AffectedStudentRef(UUID id, String displayName) {
}
