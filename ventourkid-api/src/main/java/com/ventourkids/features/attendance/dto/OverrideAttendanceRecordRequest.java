package com.ventourkids.features.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record OverrideAttendanceRecordRequest(
        @NotNull String finalStatus,
        @NotBlank String reason,
        UUID checkpointId
) {
}
