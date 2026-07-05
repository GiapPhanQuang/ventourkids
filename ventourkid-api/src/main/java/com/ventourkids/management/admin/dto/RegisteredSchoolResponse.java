package com.ventourkids.management.admin.dto;

import com.ventourkids.features.identity.entity.SchoolStatus;

import java.time.Instant;
import java.util.UUID;

public record RegisteredSchoolResponse(
        UUID schoolId,
        String name,
        String addressLine,
        String phone,
        String email,
        String websiteUrl,
        SchoolStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
