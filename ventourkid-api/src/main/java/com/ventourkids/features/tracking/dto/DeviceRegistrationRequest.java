package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DeviceRegistrationRequest(
        @NotBlank
        @Size(min = 3, max = 80)
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_.-]*")
        String deviceCode) {
}
