package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResolveTrackingAlertRequest(@NotBlank @Size(max = 1000) String note) {
}
