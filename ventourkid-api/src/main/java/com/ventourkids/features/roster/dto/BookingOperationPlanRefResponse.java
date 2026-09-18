package com.ventourkids.features.roster.dto;

import java.util.UUID;

/**
 * Lightweight booking → operation plan reference for roster/invite UI.
 */
public record BookingOperationPlanRefResponse(
        UUID operationPlanId,
        /** When set, roster is chốt — no import / manual CRUD. */
        java.time.Instant rosterLockedAt) {

    public BookingOperationPlanRefResponse(UUID operationPlanId) {
        this(operationPlanId, null);
    }
}
