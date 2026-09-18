package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Chi tiết kế hoạch vận hành + checkpoints/vehicles/prepTasks/planItems (map từ itinerary của booking).
 * {@code vehicles} gộp cả vai trò "nhóm hiện trường" — không còn danh sách groups riêng
 * (operation_groups đã bị bỏ khỏi schema, xem OperationVehicle).
 */
public record OperationPlanDetailResponse(
        UUID id,
        UUID bookingId,
        UUID bookingVersionId,
        String status,
        LocalDate plannedDate,
        UUID leadOperatorStaffProfileId,
        Instant rosterLockedAt,
        Instant schoolRosterConfirmedAt,
        String schoolRosterConfirmationChannel,
        String schoolRosterConfirmationNote,
        String schoolName,
        String tourName,
        Integer expectedStudentCount,
        Integer expectedTeacherCount,
        Integer expectedParentCount,
        /** ACTIVE roster students already imported for this plan (0 = chưa import). */
        Integer activeStudentCount,
        List<OperationCheckpointResponse> checkpoints,
        List<OperationVehicleResponse> vehicles,
        List<OperationPrepTaskResponse> prepTasks,
        List<OperationPlanItemResponse> planItems) {
}
