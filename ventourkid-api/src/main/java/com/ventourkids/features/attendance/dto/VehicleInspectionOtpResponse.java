package com.ventourkids.features.attendance.dto;

public record VehicleInspectionOtpResponse(
        String maskedDestination,
        long cooldownSeconds
) {
}
