package com.ventourkids.features.booking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Additional priced line item stored as JSONB on {@code booking_versions.additional_items}.
 * No longer a separate DB entity (table dropped).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class BookingAdditionalItem {

    private UUID id;
    private String name;
    private int quantity;
    private BigDecimal unitPrice;

    public BookingAdditionalItem() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }

    /** Stub — booking version not serialized into JSONB. */
    public void setBookingVersion(BookingVersion bookingVersion) {}
}
