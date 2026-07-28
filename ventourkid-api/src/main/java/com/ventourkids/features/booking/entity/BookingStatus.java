package com.ventourkids.features.booking.entity;

/**
 * Booking Request lifecycle status. Sequential progression enforced by
 * {@link com.ventourkids.features.booking.service.BookingStateMachine}.
 * Contract review/signing is tracked on {@code contracts.status}; booking jumps
 * {@code ACCEPTED → CONFIRMED} when the signed contract is finalized.
 */
public enum BookingStatus {
    DRAFT,
    PENDING,
    IN_CONSULTATION,
    PROPOSAL_SENT,
    ACCEPTED,
    CONFIRMED,
    /** Set externally by the Tour Operations module while the tour is in progress. */
    ONGOING,
    CANCELLED,
    /** Set externally by the Tour Operations module once the tour finishes. Not writable from this module. */
    COMPLETED
}
