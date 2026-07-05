package com.ventourkids.management.admin.dto;

import java.time.Instant;
import java.util.UUID;

public record SystemPolicyResponse(
        UUID policyId,
        String code,
        String name,
        String category,
        String value,
        String description,
        UUID updatedBy,
        Instant updatedAt
) {
}
