package com.ventourkids.management.tourguide.dto;

import com.ventourkids.management.tourguide.entity.TourGuideStatus;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record TourGuideResponse(
        UUID id,
        String guideCode,
        TourGuideStatus status,
        String licenseUrl,
        Map<String, Object> attrs,
        UUID accountId,
        String fullName,
        String email,
        String phoneNumber,
        Instant createdAt,
        Instant updatedAt) {
}
