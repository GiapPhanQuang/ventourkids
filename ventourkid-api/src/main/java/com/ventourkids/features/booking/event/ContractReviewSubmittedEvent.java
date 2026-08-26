package com.ventourkids.features.booking.event;

import com.ventourkids.features.booking.entity.ContractStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Fired after legacy {@code submitReview} routes a contract to TM review or auto-approves for signing.
 */
public record ContractReviewSubmittedEvent(
        UUID contractId,
        UUID bookingId,
        ContractStatus status,
        UUID actorAccountId,
        Instant occurredAt) {
}
