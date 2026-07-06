package com.ventourkids.management.admin.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RoleSummaryResponse(
        UUID roleId,
        String code,
        String name,
        String description,
        boolean systemRole,
        long accountCount,
        List<PermissionResponse> permissions,
        Instant updatedAt
) {
}
