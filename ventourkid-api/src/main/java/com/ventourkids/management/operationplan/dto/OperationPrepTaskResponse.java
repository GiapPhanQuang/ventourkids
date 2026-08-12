package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.OperationPrepTaskCategory;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskSource;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;

import java.util.UUID;

public record OperationPrepTaskResponse(
        UUID id,
        String title,
        String description,
        String note,
        OperationPrepTaskCategory category,
        Integer quantity,
        OperationPrepTaskStatus status,
        OperationPrepTaskSource source,
        boolean important,
        Integer dueOffsetDays) {
}
