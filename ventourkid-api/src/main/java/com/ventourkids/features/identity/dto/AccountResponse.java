package com.ventourkids.features.identity.dto;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;

import java.util.List;
import java.util.UUID;

/**
 * Represents the response containing account information.
 *
 * @param accountId   the unique identifier of the account
 * @param phoneNumber the phone number associated with the account
 * @param email       the email address associated with the account
 * @param fullName    the full name of the account holder
 * @param roles       the roles of the account (e.g., USER, ADMIN)
 * @param status      the status of the account (e.g., ACTIVE, INACTIVE)
 */
public record AccountResponse(
                UUID accountId,
                String phoneNumber,
                String email,
                String fullName,
                List<AccountRole> roles,
                AccountStatus status) {
}
