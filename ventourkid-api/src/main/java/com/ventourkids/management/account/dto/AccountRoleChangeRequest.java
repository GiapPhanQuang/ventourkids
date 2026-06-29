package com.ventourkids.management.account.dto;

import com.ventourkids.features.identity.entity.AccountRole;
import jakarta.validation.constraints.NotNull;

public record AccountRoleChangeRequest(
        @NotNull(message = "{validation.role.required}")
        AccountRole role
) {
}
