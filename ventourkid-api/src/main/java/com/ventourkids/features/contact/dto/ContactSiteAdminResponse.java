package com.ventourkids.features.contact.dto;

import java.time.Instant;
import java.util.UUID;

public record ContactSiteAdminResponse(
        UUID id,
        String email,
        String phone,
        String address,
        String workingHours,
        String supportEmail,
        String privacyEmail,
        String introText,
        boolean formEnabled,
        Instant updatedAt
) {
}
