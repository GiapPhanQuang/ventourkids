package com.ventourkids.features.booking.entity;

/**
 * Day-band for school-initiated late cancellation (aligned with contract Điều 12 rewrite).
 */
public enum TourCancellationPolicyBand {
    GTE14,
    D7_13,
    D3_6,
    LT3,
    /** OPERATOR_FAULT / FORCE_MAJEURE — not day-banded. */
    FULL_REFUND
}
