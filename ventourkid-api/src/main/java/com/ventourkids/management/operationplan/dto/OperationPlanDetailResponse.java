package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Chi tiết kế hoạch vận hành + checkpoints/vehicles/groups/prepTasks (map từ itinerary của booking). */
public record OperationPlanDetailResponse(
        UUID id,
        UUID bookingId,
        UUID bookingVersionId,
        String status,
        LocalDate plannedDate,
        UUID leadOperatorStaffProfileId,
        Instant rosterLockedAt,
        List<OperationCheckpointResponse> checkpoints,
        List<OperationVehicleResponse> vehicles,
        List<OperationGroupResponse> groups,
        List<OperationPrepTaskResponse> prepTasks) {
}
