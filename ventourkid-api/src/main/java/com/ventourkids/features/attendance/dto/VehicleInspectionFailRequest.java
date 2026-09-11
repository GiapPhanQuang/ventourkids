package com.ventourkids.features.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

public record VehicleInspectionFailRequest(
        @NotNull UUID planItemId,
        UUID operationVehicleId,
        @NotBlank
        @Pattern(regexp = "^\\d{6}$", message = "OTP must be 6 digits")
        String otpCode,
        @NotNull
        @Size(min = 1)
        Map<String, Boolean> checks,
        @NotBlank
        @Size(max = 2000)
        String reason
) {
}
