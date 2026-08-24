package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * ADR-ALT-ASSIGN: Sale báo bận / chuyển booking — lý do bắt buộc để audit.
 */
public class DeclineBookingRequest {

    @NotBlank(message = "reason is required")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
