package com.ktbms.iam.domain.enums;

/** UC-AUTH-07: Data anonymization request lifecycle. */
public enum AnonymizationRequestStatus {
    REQUESTED,
    IDENTITY_VERIFIED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    SCHEDULED,
    COMPLETED,
    FAILED
}
