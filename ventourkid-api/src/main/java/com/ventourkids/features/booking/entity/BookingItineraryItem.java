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

    /** Lineage: kept package stop vs sales-added stop on a package-based proposal. */
    public static final String ORIGIN_PACKAGE = "PACKAGE";
    public static final String ORIGIN_ADDED = "ADDED";

    private UUID id;
    private Instant startDatetime;
    private ActivityKind kind = ActivityKind.NORMAL;
    private UUID activityId;
    /** Source package itinerary row when {@link #origin} is {@link #ORIGIN_PACKAGE}; null for added stops. */
    private UUID packageItineraryItemId;
    /** {@link #ORIGIN_PACKAGE} or {@link #ORIGIN_ADDED}; null for school pickup/dropoff slots. */
    private String origin;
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

    public UUID getPackageItineraryItemId() {
        return packageItineraryItemId;
    }

    public void setPackageItineraryItemId(UUID packageItineraryItemId) {
        this.packageItineraryItemId = packageItineraryItemId;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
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
