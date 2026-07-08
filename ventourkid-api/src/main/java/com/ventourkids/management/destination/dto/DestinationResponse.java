package com.ventourkids.management.destination.dto;

import com.ventourkids.management.destination.entity.DestinationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Response payload for destination partner endpoints (KTBMS-DESTINATION-EDS-001 §8.2).
 */
public record DestinationResponse(
        UUID id,
        String name,
        String contactFullName,
        String phone,
        String email,
        String address,
        BigDecimal lastUpdatedPrice,
        Double latitude,
        Double longitude,
        DestinationStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
