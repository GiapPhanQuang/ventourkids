package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Tour Manager gán booking chưa nhận cho một Sales Staff cụ thể. */
public class AssignBookingRequest {
    @NotNull
    private UUID salesStaffProfileId;

    public UUID getSalesStaffProfileId() {
        return salesStaffProfileId;
    }

    public void setSalesStaffProfileId(UUID salesStaffProfileId) {
        this.salesStaffProfileId = salesStaffProfileId;
    }
}
