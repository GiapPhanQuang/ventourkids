package com.ventourkids.features.roster.entity;

/**
 * Account linking status for an accompanying adult (booking_roster_accompanying.account_provision_status).
 */
public enum AccompanyingProvisionStatus {
    PENDING,
    PROVISIONED,
    LINKED_EXISTING,
    FAILED,
    NOT_REQUIRED
}
