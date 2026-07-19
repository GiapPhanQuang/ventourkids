package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;

import java.util.UUID;

public record TrackerReplacementPreviewDto(
        UUID oldAssignmentId,
        String oldDeviceCode,
        String newDeviceCode,
        UUID operationPlanId,
        UUID operationVehicleId,
        AssignmentTargetType targetType,
        boolean newDeviceReady) {
}
