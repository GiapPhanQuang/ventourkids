package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

public record OperationGroupResponse(
        UUID id,
        String name,
        UUID operationVehicleId,
        UUID tourGuideProfileId,
        String tourGuideFullName,
        String teacherName,
        String teacherPhone,
        String trackerDeviceCode,
        int studentCount) {
}
