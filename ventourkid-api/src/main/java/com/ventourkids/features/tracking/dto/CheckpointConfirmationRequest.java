package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record CheckpointConfirmationRequest(
        @NotNull UUID checkpointId,
        @NotBlank @Pattern(regexp = "ARRIVAL|DEPARTURE") String eventType,
        @NotBlank @Size(max = 120) String idempotencyKey,
        Instant occurredAt) {
}
