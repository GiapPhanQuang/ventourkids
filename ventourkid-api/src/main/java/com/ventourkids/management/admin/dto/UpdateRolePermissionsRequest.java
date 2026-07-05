package com.ventourkids.management.admin.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record UpdateRolePermissionsRequest(
        @NotNull List<UUID> permissionIds,
        String reason
) {
}
