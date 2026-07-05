package com.ventourkids.management.tourcatalog.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

/**
 * Request body for adding one itinerary stop to a tour package
 * (KTBMS-TOURPACKAGE-EDS-001 §8.2).
 */
public class AddItineraryItemRequest {

    @NotNull
    private Instant startTime;

    @NotNull
    private UUID activityId;

    public Instant getStartTime() {
        return startTime;
    }

    public void setStartTime(Instant startTime) {
        this.startTime = startTime;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public void setActivityId(UUID activityId) {
        this.activityId = activityId;
    }
}
