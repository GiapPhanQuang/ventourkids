package com.ventourkids.features.tracking.dto;

import java.time.LocalDate;
import java.util.UUID;

public record TrackingOperationSummaryDto(
        UUID operationPlanId,
        UUID bookingId,
        String status,
        LocalDate tourDate,
        UUID schoolId,
        String schoolName,
        long vehicleCount,
        long activeTrackerCount,
        boolean managerClaimable) {
}
