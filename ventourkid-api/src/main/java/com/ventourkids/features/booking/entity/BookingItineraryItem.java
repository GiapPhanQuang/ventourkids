package com.ventourkids.features.booking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ventourkids.management.activity.entity.ActivityKind;

import java.time.Instant;
import java.util.UUID;

/**
 * Itinerary line item stored as JSONB on {@code booking_versions.itinerary}.
 * Table {@code booking_itinerary_items} was dropped; fields mirror the JSON shape
 * (including title/description/sort_order from BOOKING-EDS-001 §5.4c).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class BookingItineraryItem {

    private UUID id;
    private Instant startDatetime;
    private ActivityKind kind = ActivityKind.NORMAL;
    private UUID activityId;
    /** Tiêu đề bước lịch trình (đóng băng lúc gửi đề xuất). */
    private String title;
    private String description;
    private int sortOrder;
    private Instant createdAt;
    private Instant updatedAt;

    public BookingItineraryItem() {}

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Instant getStartDatetime() {
        return startDatetime;
    }

    public void setStartDatetime(Instant startDatetime) {
        this.startDatetime = startDatetime;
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

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    /** Stub — parent booking version is not embedded in JSONB. */
    public void setBookingVersion(BookingVersion bookingVersion) {
    }

    public BookingVersion getBookingVersion() {
        return null;
    }
}
