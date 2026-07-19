package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record CreateTrackingIncidentRequest(
        @NotBlank @Size(max = 30) String incidentType,
        @NotBlank @Size(max = 20) String severity,
        @NotBlank @Size(max = 300) String title,
        @Size(max = 5000) String description,
        Instant incidentTime,
        @Size(max = 500) String locationText,
        Double latitude,
        Double longitude,
        UUID lastCheckpointId,
        Set<UUID> affectedRosterStudentIds,
        boolean offlineCreated,
        @NotNull @Size(max = 120) String idempotencyKey) {
}
