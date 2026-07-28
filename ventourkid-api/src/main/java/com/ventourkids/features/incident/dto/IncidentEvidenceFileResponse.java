package com.ventourkids.features.incident.dto;

import java.util.UUID;

/** Response after uploading an evidence file before attaching it to a report. */
public record IncidentEvidenceFileResponse(
        UUID documentMetadataId,
        String fileUrl) {
}
