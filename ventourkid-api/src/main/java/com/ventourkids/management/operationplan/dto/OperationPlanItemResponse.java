package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Operational item on itinerary spine (ATTENDANCE / LIVESTREAM). */
public record OperationPlanItemResponse(
        UUID id,
        String itemKind,
        UUID anchorCheckpointId,
        UUID activityId,
        UUID operationVehicleId,
        boolean required,
        String title,
        Instant plannedStart,
        Instant plannedEnd,
        int sortOrder,
        Map<String, Object> config,
        PlanItemExecutionSummary executionSummary) {
}
