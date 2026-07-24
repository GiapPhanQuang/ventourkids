package com.ventourkids.features.booking.entity;

/**
 * Booking Request lifecycle status. Sequential progression enforced by
 * BookingStateMachine per BR-117 (see ADR-03).
 */
public enum BookingStatus {
    DRAFT,
    PENDING,
    IN_CONSULTATION,
    PROPOSAL_SENT,
    ACCEPTED,
    CONTRACT_UPLOADED,
    CONTRACT_APPROVED,
    CONFIRMED,
    /** Set externally by the Tour Operations module while the tour is in progress. */
    ONGOING,
    CANCELLED,
    /** Set externally by the Tour Operations module once the tour finishes. Not writable from this module. */
    COMPLETED
}
