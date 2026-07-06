package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;

public record DeviceRegistrationRequest(
        @NotBlank String deviceCode,
        @NotBlank String credentialRef) {
}
