package com.ventourkids.management.admin.dto;

import com.ventourkids.management.admin.entity.ExpirationAction;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateDataRetentionPolicyRequest(
        @NotNull @Min(1) Integer retentionDays,
        @NotNull ExpirationAction expirationAction,
        String reason
) {
}
