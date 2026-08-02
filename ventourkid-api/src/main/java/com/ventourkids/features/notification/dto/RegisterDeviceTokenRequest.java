package com.ventourkids.features.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterDeviceTokenRequest(
        @NotBlank @Size(max = 512) String token,
        @Size(max = 20) String platform,
        @Size(max = 120) String deviceId) {
}
