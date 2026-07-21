package com.ventourkids.features.booking.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy booking status history — table dropped. Writers now use
 * {@link com.ventourkids.features.identity.entity.AuditLog} with domain=BOOKING action=STATUS_CHANGE.
 * Stub retained for compile compatibility.
 */
public class BookingStatusHistory {

    private UUID id;
    private Booking booking;
    private BookingStatus fromStatus;
    private BookingStatus toStatus;
    private UUID actorAccountId;
    private String reason;
    private Instant occurredAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Booking getBooking() { return booking; }
    public void setBooking(Booking booking) { this.booking = booking; }
    public BookingStatus getFromStatus() { return fromStatus; }
    public void setFromStatus(BookingStatus fromStatus) { this.fromStatus = fromStatus; }
    public BookingStatus getToStatus() { return toStatus; }
    public void setToStatus(BookingStatus toStatus) { this.toStatus = toStatus; }
    public UUID getActorAccountId() { return actorAccountId; }
    public void setActorAccountId(UUID actorAccountId) { this.actorAccountId = actorAccountId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getOccurredAt() { return occurredAt; }
}
