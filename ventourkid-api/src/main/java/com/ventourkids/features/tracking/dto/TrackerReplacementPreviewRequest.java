package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;

public record TrackerReplacementPreviewRequest(@NotBlank String newDeviceQrPayload) {
}
