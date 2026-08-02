package com.ventourkids.features.booking.event;

import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.service.BookingTransitionEvent;

import java.time.Instant;
import java.util.UUID;

public record BookingStatusChangedEvent(
        UUID bookingId,
        BookingStatus fromStatus,
        BookingStatus toStatus,
        BookingTransitionEvent transitionEvent,
        UUID actorAccountId,
        Instant occurredAt) {
}
