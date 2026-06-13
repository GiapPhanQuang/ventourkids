package com.ktbms.iam.domain.enums;

/**
 * Account lifecycle states. BR-14: locked/suspended/anonymized accounts cannot access the system.
 */
public enum AccountStatus {
    PENDING_VERIFICATION,
    ACTIVE,
    LOCKED,
    SUSPENDED,
    DEACTIVATED,
    ANONYMIZED
}
