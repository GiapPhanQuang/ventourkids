package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;

public record DeviceCredentialRotationRequest(
        @NotBlank String credentialRef) {
}
