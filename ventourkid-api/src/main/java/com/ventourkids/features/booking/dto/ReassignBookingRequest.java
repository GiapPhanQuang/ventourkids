package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * ADR-ALT-ASSIGN: Request body cho Manager chuyển giao booking sang Sale khác.
 */
public class ReassignBookingRequest {

    @NotNull(message = "toSalesProfileId is required")
    private UUID toSalesProfileId;

    @NotBlank(message = "reason is required")
    private String reason;

    public UUID getToSalesProfileId() {
        return toSalesProfileId;
    }

    public void setToSalesProfileId(UUID toSalesProfileId) {
        this.toSalesProfileId = toSalesProfileId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
