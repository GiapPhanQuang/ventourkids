package com.ventourkids.management.admin.dto;

import com.ventourkids.management.admin.entity.ExpirationAction;

import java.time.Instant;
import java.util.UUID;

public record DataRetentionPolicyResponse(
        UUID policyId,
        String code,
        String name,
        Integer retentionDays,
        ExpirationAction expirationAction,
        String description,
        UUID updatedBy,
        Instant updatedAt
) {
}
