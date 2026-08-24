package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingTransferHistory;

import java.time.Instant;
import java.util.UUID;

/** Assignment/reassignment audit row for manager sales workload views. */
public record BookingTransferHistoryResponse(
        UUID id,
        UUID bookingId,
        String bookingDisplayName,
        UUID fromSalesProfileId,
        String fromSalesName,
        UUID toSalesProfileId,
        String toSalesName,
        BookingTransferHistory.AssignmentType assignmentType,
        UUID triggeredByAccountId,
        String reason,
        Instant createdAt) {
}
