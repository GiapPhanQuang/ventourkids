package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GpsGapReportRequest(
        @NotBlank @Size(min = 3, max = 240) String reason,
        @Size(max = 80) String action,
        String checkpointId) {
}
