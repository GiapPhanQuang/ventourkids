package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record ActualHeadcountViewResponse(
        UUID planItemId,
        UUID operationVehicleId,
        int plannedStudentCount,
        int plannedTeacherCount,
        int plannedParentCount,
        Integer studentCount,
        Integer teacherCount,
        Integer parentCount,
        Integer totalCount,
        String photoUrl,
        Instant submittedAt,
        UUID submittedBy
) {
}
