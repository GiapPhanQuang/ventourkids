package com.ventourkids.management.tourcatalog.dto;

import com.ventourkids.management.activity.entity.ActivityKind;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.UUID;

/**
 * Request body for adding one itinerary stop to a tour package
 * (KTBMS-TOURPACKAGE-EDS-001 §8.2).
 *
 * <p>Schedule is relative: {@code dayNo} (1-based day in package) + {@code timeOfDay}
 * (clock only). Absolute calendar dates belong to bookings, not package templates.</p>
 */
public class AddItineraryItemRequest {

    @Min(1)
    private Integer dayNo = 1;

    @NotNull
    private LocalTime timeOfDay;

    @Size(max = 200)
    private String title;

    private String description;

    private Integer sortOrder;

    /** Defaults to NORMAL when omitted. */
    private ActivityKind kind;

    /** Required only when {@link #kind} is NORMAL; ignored for PICKUP/DROPOFF. */
    private UUID activityId;

    public Integer getDayNo() {
        return dayNo;
    }

    public void setDayNo(Integer dayNo) {
        this.dayNo = dayNo;
    }

    public LocalTime getTimeOfDay() {
        return timeOfDay;
    }

    public void setTimeOfDay(LocalTime timeOfDay) {
        this.timeOfDay = timeOfDay;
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
