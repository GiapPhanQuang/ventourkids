package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.UUID;

public record OperationVehicleResponse(
        UUID id,
        String vehicleType,
        UUID vehicleId,
        Integer seatCapacity,
        String plateNumber,
        String driverName,
        String driverPhone,
        UUID tourGuideProfileId,
        String tourGuideFullName,
        String trackerDeviceCode,
        String externalLabel,
        int studentCount,
        Instant createdAt,
        Instant updatedAt) {
}
