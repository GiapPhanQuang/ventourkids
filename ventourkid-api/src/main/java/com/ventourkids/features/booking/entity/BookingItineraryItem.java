package com.ventourkids.features.booking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ventourkids.management.activity.entity.ActivityKind;

import java.time.Instant;
import java.util.UUID;

/**
 * Itinerary line item stored as JSONB on {@code booking_versions.itinerary}.
 * No longer a separate DB entity (table dropped).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class BookingItineraryItem {

    private UUID id;
    private Instant startDatetime;
    private ActivityKind kind = ActivityKind.NORMAL;
    private UUID activityId;

    public BookingItineraryItem() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Instant getStartDatetime() { return startDatetime; }
    public void setStartDatetime(Instant startDatetime) { this.startDatetime = startDatetime; }
    public ActivityKind getKind() { return kind; }
    public void setKind(ActivityKind kind) { this.kind = kind; }
    public UUID getActivityId() { return activityId; }
    public void setActivityId(UUID activityId) { this.activityId = activityId; }

    /** Stub — booking version not serialized into JSONB. */
    public void setBookingVersion(BookingVersion bookingVersion) {}
    public BookingVersion getBookingVersionIgnored() { return null; }
}
