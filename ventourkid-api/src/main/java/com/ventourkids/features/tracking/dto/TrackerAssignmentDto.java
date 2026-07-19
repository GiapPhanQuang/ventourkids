package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerAssignment;

import java.util.UUID;

public record TrackerAssignmentDto(
        UUID id,
        String deviceCode,
        AssignmentTargetType targetType,
        UUID targetId,
        UUID operationPlanId,
        UUID operationVehicleId,
        UUID rosterStudentId,
        String selectedTrackerReason,
        boolean schoolConfirmedAuthorization,
        boolean active,
        boolean replaced) {

    public static TrackerAssignmentDto from(TrackerAssignment assignment) {
        return new TrackerAssignmentDto(
                assignment.getId(),
                assignment.getDevice().getDeviceCode(),
                assignment.getTargetType(),
                assignment.getTargetId(),
                assignment.getOperationPlanId(),
                assignment.getOperationVehicleId(),
                assignment.getRosterStudentId(),
                assignment.getSelectedTrackerReason(),
                assignment.isSchoolConfirmedAuthorization(),
                assignment.isActive(),
                assignment.isReplaced());
    }
}
