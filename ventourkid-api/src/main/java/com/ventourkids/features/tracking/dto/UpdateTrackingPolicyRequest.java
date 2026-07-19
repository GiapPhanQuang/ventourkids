package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateTrackingPolicyRequest(
        @Min(30) @Max(3600) int staleSeconds,
        @Min(60) @Max(86400) int offlineSeconds,
        @Min(60) @Max(7200) int stopSeconds,
        @NotNull @DecimalMin("10") @DecimalMax("160") BigDecimal speedLimitKph,
        @Min(20) @Max(2000) int checkpointRadiusMeters,
        @Min(20) @Max(2000) int schoolRadiusMeters,
        @Min(20) @Max(2000) int selectedStudentRadiusMeters,
        @Min(0) @Max(180) int etaDelayMinutes) {
}
