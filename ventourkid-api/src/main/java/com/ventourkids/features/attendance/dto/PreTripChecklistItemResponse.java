package com.ventourkids.features.attendance.dto;

import com.ventourkids.management.operationplan.entity.OperationPrepTaskCategory;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;

import java.time.Instant;
import java.util.UUID;

public record PreTripChecklistItemResponse(
        UUID id,
        String title,
        String description,
        String note,
        OperationPrepTaskCategory category,
        Integer quantity,
        boolean important,
        OperationPrepTaskStatus status,
        boolean checked,
        Instant updatedAt
) {
}
