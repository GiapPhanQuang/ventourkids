package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.UUID;

/** Một checkpoint trong lịch trình vận hành (map từ booking itinerary). */
public record OperationCheckpointResponse(
        UUID id,
        int sortOrder,
        String kind,
        UUID activityId,
        String name,
        String description,
        Instant plannedStart,
        Instant plannedEnd,
        Double latitude,
        Double longitude,
        Instant mealAllergyConfirmedAt,
        String activityName,
        String destinationName) {
}
