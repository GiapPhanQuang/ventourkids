package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record TrackingSosRequest(
        @NotNull UUID assignmentId,
        @Size(max = 500) String message,
        @NotNull Boolean confirmed) {
}
