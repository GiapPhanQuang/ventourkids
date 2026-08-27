package com.ventourkids.features.booking.event;

import com.ventourkids.features.booking.entity.TourCancellationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Fired after a late tour-cancellation request is created or rejected (not on execute — that uses BookingStatusChangedEvent). */
public record TourCancellationLifecycleEvent(
        UUID cancellationId,
        UUID bookingId,
        TourCancellationStatus status,
        UUID actorAccountId,
        String reason,
        BigDecimal suggestedRefund,
        Instant occurredAt) {
}
