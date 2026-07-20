package com.ventourkids.management.tourguide.dto;

import com.ventourkids.management.tourguide.entity.TourGuideStatus;

import java.time.Instant;
import java.util.UUID;

public record TourGuideResponse(
        UUID id,
        String guideCode,
        TourGuideStatus status,
        String licenseUrl,
        UUID accountId,
        String fullName,
        String email,
        String phoneNumber,
        Instant createdAt,
        Instant updatedAt) {
}
