package com.ventourkids.features.identity.entity;

/**
 * Represents the status of an account in the system.
 */
public enum AccountStatus {
    ACTIVE,
    LOCKED,
    SUSPENDED,
    DEACTIVATED,
    ANONYMIZED,
    PENDING_SCHOOL_REVIEW,
    PHONE_VERIFICATION_PENDING,
    ADMIN_APPROVAL_PENDING,
    REVISION_REQUIRED,
    FINAL_REJECTED
}
