package com.ventourkids.features.incident.dto;

import com.ventourkids.features.incident.entity.EvidenceType;

import java.time.Instant;
import java.util.UUID;

/**
 * Response DTO for a single evidence item attached to an incident (UC-INC-02).
 */
public record IncidentEvidenceResponse(
        UUID id,
        UUID incidentId,
        EvidenceType evidenceType,
        String fileUrl,
        String noteContent,
        String description,
        UUID uploadedBy,
        Instant uploadedAt) {
}
