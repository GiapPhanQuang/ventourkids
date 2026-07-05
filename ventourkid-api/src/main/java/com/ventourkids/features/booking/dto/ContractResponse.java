package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.ContractStatus;

import java.time.Instant;
import java.util.UUID;

public record ContractResponse(
        UUID id,
        UUID bookingVersionId,
        UUID bookingId,
        ContractStatus status,
        UUID signedDocumentId,
        String rejectionReason,
        Instant submittedAt,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt) {
}
