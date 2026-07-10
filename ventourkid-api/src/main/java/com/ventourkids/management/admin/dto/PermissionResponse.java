package com.ventourkids.management.admin.dto;

import java.util.UUID;

public record PermissionResponse(
        UUID permissionId,
        String code,
        String name,
        String description
) {
}
