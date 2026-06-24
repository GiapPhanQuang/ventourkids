package com.ventourkids.features.identity.dto;

import com.ventourkids.features.identity.entity.AccountRole;

import java.util.List;
import java.util.UUID;

/**
 * Describes the authenticated account and its effective permissions.
 *
 * @param accountId   the authenticated account identifier
 * @param phoneNumber the normalized account phone number
 * @param email       the optional normalized email address
 * @param fullName    the account display name
 * @param roles       the account roles
 * @param permissions permission codes currently granted by the server
 */
public record AuthSessionResponse(
        UUID accountId,
        String phoneNumber,
        String email,
        String fullName,
        List<AccountRole> roles,
        List<String> permissions) {
}
