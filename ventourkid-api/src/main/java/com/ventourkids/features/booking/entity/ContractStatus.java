package com.ventourkids.features.booking.entity;

/**
 * Contract status, independent from BookingStatus. See ADR-04, BR-11, BR-12.
 */
public enum ContractStatus {
    DRAFT,
    SUBMITTED,
    APPROVED,
    REJECTED
}
