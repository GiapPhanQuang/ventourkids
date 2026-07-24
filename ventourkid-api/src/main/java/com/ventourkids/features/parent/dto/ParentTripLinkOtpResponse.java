package com.ventourkids.features.parent.dto;

import java.util.UUID;

public record ParentTripLinkOtpResponse(
        UUID rosterStudentId,
        String parentPhoneMasked,
        long ttlSeconds
) {
}
