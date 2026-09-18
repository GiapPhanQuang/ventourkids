package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.UUID;

public record PlanItemExecutionSummary(
        String status,
        int completedVehicles,
        int totalVehicles,
        UUID latestSessionId,
        Instant actualStartedAt,
        Instant actualEndedAt,
        String scheduleWarning) {

    public static PlanItemExecutionSummary notStarted(int totalVehicles) {
        return new PlanItemExecutionSummary(
                "NOT_STARTED", 0, totalVehicles, null, null, null, null);
    }
}
