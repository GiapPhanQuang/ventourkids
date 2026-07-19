package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResolveTrackingIncidentRequest(@NotBlank @Size(max = 5000) String note) {
}
