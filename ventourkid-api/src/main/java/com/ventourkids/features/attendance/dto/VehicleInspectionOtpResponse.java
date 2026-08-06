package com.ventourkids.features.attendance.dto;

public record VehicleInspectionOtpResponse(
        String maskedDestination,
        long cooldownSeconds,
        /** EMAIL or SMS — channel that actually delivered the OTP. */
        String deliveryChannel
) {
}
