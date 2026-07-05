package com.ventourkids.management.activity.dto;

import com.ventourkids.management.activity.entity.ActivityStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Response payload for activity endpoints. {@code destinationName} is
 * denormalized for list rendering (KTBMS-ACTIVITY-EDS-001 §8.2).
 */
public record ActivityResponse(
        UUID id,
        String name,
        String detail,
        UUID destinationId,
        String destinationName,
        ActivityStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
