package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record ActualHeadcountSubmitResponse(
        UUID planItemId,
        UUID operationVehicleId,
        int studentCount,
        int teacherCount,
        int parentCount,
        int totalCount,
        String photoUrl,
        Instant submittedAt,
        UUID submittedBy
) {
}
