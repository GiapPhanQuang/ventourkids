package com.ventourkids.management.tourcatalog.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ventourkids.management.activity.entity.ActivityKind;

import java.time.LocalTime;
import java.util.UUID;

/**
 * One itinerary stop with denormalized activity/destination names for
 * rendering (KTBMS-TOURPACKAGE-EDS-001 §8.2).
 *
 * <p>For a generic anchor slot ({@code kind = PICKUP/DROPOFF}) there is no
 * concrete activity yet, so {@code activityId}/{@code destinationId}/
 * {@code destinationName} are null and {@code activityName} holds a generic
 * label; the real school activity is resolved at booking time.</p>
 */
public record TourPackageItineraryItemResponse(
        UUID id,
        int dayNo,
        @JsonFormat(pattern = "HH:mm") LocalTime timeOfDay,
        ActivityKind kind,
        String title,
        String description,
        int sortOrder,
        UUID activityId,
        String activityName,
        UUID destinationId,
        String destinationName) {
}
