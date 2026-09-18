package com.ventourkids.management.admin.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CompletedPlanOptionResponse(
        UUID operationPlanId,
        UUID bookingId,
        String tourName,
        String schoolName,
        LocalDate plannedDate,
        Instant completedAt
) {
}
