package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.VehicleJourney;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record VehicleJourneyDto(
        UUID id,
        UUID operationPlanId,
        UUID operationVehicleId,
        LocalDate serviceDate,
        String status,
        Instant departedAt,
        Instant arrivedAt,
        Instant completedAt,
        UUID startedByAccountId,
        UUID completedByAccountId) {
    public static VehicleJourneyDto from(VehicleJourney value) {
        return new VehicleJourneyDto(value.getId(), value.getOperationPlanId(), value.getOperationVehicleId(),
                value.getServiceDate(), value.getStatus(), value.getDepartedAt(), value.getArrivedAt(),
                value.getCompletedAt(), value.getStartedByAccountId(), value.getCompletedByAccountId());
    }
}
