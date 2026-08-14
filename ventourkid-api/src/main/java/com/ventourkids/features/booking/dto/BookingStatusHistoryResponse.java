package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingStatus;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** BR-118 — one row per Booking.status transition. */
public record BookingStatusHistoryResponse(
        UUID id,
        BookingStatus fromStatus,
        BookingStatus toStatus,
        UUID actorAccountId,
        String reason,
        Instant occurredAt,
        Map<String, Object> payload) {
}
