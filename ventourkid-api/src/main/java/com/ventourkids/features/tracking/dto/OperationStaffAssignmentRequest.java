package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;
import java.util.UUID;

public record OperationStaffAssignmentRequest(
        @NotNull UUID accountId,
        @NotBlank
        @Pattern(regexp = "TOUR_OPERATOR_STAFF|TOUR_GUIDE") String dutyRole,
        Instant validFrom,
        Instant validUntil) {
}
