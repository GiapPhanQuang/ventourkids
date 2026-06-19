package com.ventourkids.features.identity.dto;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;

import java.util.UUID;

public record AccountResponse(
        UUID accountId,
        String phoneNumber,
        String email,
        String fullName,
        AccountRole role,
        AccountStatus status
) {
}
