package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Operational item on itinerary spine.
 * {@code config} is the active kind JSON (compat). Prefer the named maps when present.
 */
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
        Map<String, Object> attendanceConfig,
        Map<String, Object> livestreamConfig,
        Map<String, Object> vehicleInspectionConfig,
        Map<String, Object> actualHeadcountConfig,
        PlanItemExecutionSummary executionSummary) {
}
