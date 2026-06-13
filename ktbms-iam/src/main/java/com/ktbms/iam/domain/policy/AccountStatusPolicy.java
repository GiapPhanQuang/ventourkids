package com.ktbms.iam.domain.policy;

import com.ktbms.iam.domain.enums.AccountStatus;

import java.util.Set;

/**
 * Centralised account status gating logic (BR-14, ADR-002).
 * Used by AccountStatusFilter and service layer.
 */
public final class AccountStatusPolicy {

    /** Statuses that must NOT be allowed to authenticate or access protected endpoints. */
    public static final Set<AccountStatus> BLOCKED_STATUSES = Set.of(
        AccountStatus.LOCKED,
        AccountStatus.SUSPENDED,
        AccountStatus.DEACTIVATED,
        AccountStatus.ANONYMIZED
    );

    private AccountStatusPolicy() {}

    /**
     * Returns true when the status allows login/access.
     * IAM-TC-008: all four blocked statuses must return false.
     */
    public static boolean isAccessAllowed(AccountStatus status) {
        return !BLOCKED_STATUSES.contains(status);
    }

    /**
     * Returns true when unlock is legal for the given status.
     * IAM-TC-013: ANONYMIZED accounts must not be unlocked (IAM-011).
     */
    public static boolean canUnlock(AccountStatus status) {
        return status == AccountStatus.LOCKED;
    }

    /**
     * Returns true when anonymization is irreversible (terminal state).
     * ADR-004: once anonymized, account cannot be reactivated.
     */
    public static boolean isTerminal(AccountStatus status) {
        return status == AccountStatus.ANONYMIZED;
    }
}
