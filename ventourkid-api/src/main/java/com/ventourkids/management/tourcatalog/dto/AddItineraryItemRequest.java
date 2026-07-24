package com.ventourkids.management.tourcatalog.dto;

import com.ventourkids.management.activity.entity.ActivityKind;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Request body for adding one itinerary stop to a tour package
 * (KTBMS-TOURPACKAGE-EDS-001 §8.2).
 *
 * <p>{@code kind} selects the slot type
 * (ADR-BOOKING-student-pickup-dropoff-and-school-anchor, option B):</p>
 * <ul>
 *   <li>{@code NORMAL} (default) — {@code activityId} is required and points to
 *       a catalog activity.</li>
 *   <li>{@code PICKUP}/{@code DROPOFF} — a generic anchor slot; {@code activityId}
 *       is ignored (resolved per-school at booking time). Only the time matters.</li>
 * </ul>
 */
public class AddItineraryItemRequest {

    @NotNull
    private Instant startTime;

    @Size(max = 200)
    private String title;

    private String description;

    private Integer sortOrder;

    /** Defaults to NORMAL when omitted (backward compatible with existing clients). */
    private ActivityKind kind;

    /** Required only when {@link #kind} is NORMAL; ignored for PICKUP/DROPOFF. */
    private UUID activityId;

    public Instant getStartTime() {
        return startTime;
    }

    public void setStartTime(Instant startTime) {
        this.startTime = startTime;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public ActivityKind getKind() {
        return kind;
    }

    public void setKind(ActivityKind kind) {
        this.kind = kind;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public void setActivityId(UUID activityId) {
        this.activityId = activityId;
    }
}
