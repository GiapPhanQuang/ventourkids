package com.ventourkids.features.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OverrideAttendanceRecordRequest(
        @NotNull String finalStatus,
        @NotBlank String reason
) {
}
