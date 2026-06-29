package com.ventourkids.features.identity.entity;

/**
 * Represents the status of a school representative registration request.
 */
public enum RegistrationRequestStatus {
    PENDING_PHONE_VERIFICATION,
    PENDING_ADMIN_APPROVAL,
    REVISION_REQUIRED,
    APPROVED,
    FINAL_REJECTED,
    CANCELLED,
    EXPIRED
}
