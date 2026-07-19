package com.ventourkids.features.tracking.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record IncidentSnapshotDto(
        UUID incidentId,
        Instant capturedFrom,
        Instant capturedTo,
        JsonNode snapshot) {
}
