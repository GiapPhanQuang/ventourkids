package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;

public record TrackerReplacementRequest(
        @NotBlank String newDeviceQrPayload,
        @NotBlank String reason) {
}
