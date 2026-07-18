package com.ventourkids.features.parent.dto;

import java.time.Instant;
import java.util.UUID;

public record ParentTripLinkVerifyResponse(
        UUID linkId,
        UUID bookingId,
        UUID rosterStudentId,
        String status,
        Instant expiresAt
) {
}
