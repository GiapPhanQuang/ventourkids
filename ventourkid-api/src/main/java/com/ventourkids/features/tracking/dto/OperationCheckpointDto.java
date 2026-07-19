package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.OperationCheckpoint;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OperationCheckpointDto(
        UUID id,
        UUID operationPlanId,
        String checkpointType,
        int sequenceNo,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        int radiusMeters,
        String locationStatus,
        Instant plannedArrivalAt,
        Instant plannedDepartureAt) {
    public static OperationCheckpointDto from(OperationCheckpoint value) {
        return new OperationCheckpointDto(value.getId(), value.getOperationPlanId(), value.getCheckpointType(),
                value.getSequenceNo(), value.getName(), value.getAddress(), value.getLatitude(),
                value.getLongitude(), value.getRadiusMeters(), value.getLocationStatus(),
                value.getPlannedArrivalAt(), value.getPlannedDepartureAt());
    }
}
