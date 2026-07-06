package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record TrackerAssignmentRequest(
        @NotBlank String deviceCode,
        @NotNull AssignmentTargetType targetType,
        @NotNull UUID targetId,
        @NotNull UUID operationPlanId,
        String selectedTrackerReason,
        boolean schoolConfirmedAuthorization) {
}
