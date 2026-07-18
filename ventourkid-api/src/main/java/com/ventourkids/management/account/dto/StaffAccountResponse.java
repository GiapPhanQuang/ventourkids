package com.ventourkids.management.account.dto;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;

import java.util.UUID;

public record StaffAccountResponse(
        UUID accountId,
        String fullName,
        String email,
        String phoneNumber,
        AccountRole role,
        UUID staffProfileId,
        AccountStatus status
) {
}
