package com.ventourkids.features.booking.dto;

/** Structured details for a booking cancellation. */
public record BookingCancellationRequest(
        String reason,
        String requestedBy,
        String requestChannel) {
}
