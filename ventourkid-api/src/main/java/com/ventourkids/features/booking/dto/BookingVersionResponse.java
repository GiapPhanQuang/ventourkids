package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingVersionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BookingVersionResponse(
        UUID id,
        UUID bookingId,
        int versionNo,
        BookingVersionStatus status,
        BigDecimal pricePerStudent,
        BigDecimal depositAmount,
        LocalDate paymentDueDate,
        LocalDate proposalValidUntil,
        String paymentTerms,
        Instant createdAt,
        Instant updatedAt) {
}
