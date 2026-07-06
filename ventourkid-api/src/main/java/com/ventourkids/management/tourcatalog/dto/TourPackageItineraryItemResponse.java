package com.ventourkids.management.tourcatalog.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One itinerary stop with denormalized activity/destination names for
 * rendering (KTBMS-TOURPACKAGE-EDS-001 §8.2).
 */
public record TourPackageItineraryItemResponse(
        UUID id,
        Instant startTime,
        UUID activityId,
        String activityName,
        UUID destinationId,
        String destinationName) {
}
