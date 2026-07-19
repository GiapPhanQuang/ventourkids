package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.OperationStaffAssignment;

import java.time.Instant;
import java.util.UUID;

public record OperationStaffAssignmentDto(
        UUID id,
        UUID operationPlanId,
        UUID accountId,
        String dutyRole,
        String status,
        UUID assignedByAccountId,
        Instant assignedAt,
        Instant validFrom,
        Instant validUntil) {
    public static OperationStaffAssignmentDto from(OperationStaffAssignment value) {
        return new OperationStaffAssignmentDto(value.getId(), value.getOperationPlanId(), value.getAccountId(),
                value.getDutyRole(), value.getStatus(), value.getAssignedByAccountId(), value.getAssignedAt(),
                value.getValidFrom(), value.getValidUntil());
    }
}
