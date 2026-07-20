package com.ventourkids.features.booking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/**
 * Vehicle line stored as JSONB on {@code booking_versions.vehicles}.
 * No longer a separate DB entity (table dropped).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class BookingVersionVehicle {

    private UUID id;
    private String vehicleType;
    private int quantity;
    private String note;
    private int sortOrder;

    public BookingVersionVehicle() {}

    public BookingVersionVehicle(String vehicleType, int quantity, String note, int sortOrder) {
        this.vehicleType = vehicleType;
        this.quantity = quantity;
        this.note = note;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }

    /** Stub — booking version not serialized into JSONB. */
    public void setBookingVersion(BookingVersion bookingVersion) {}
}
