package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ParentFaceAuthorizationRequest(
        @NotNull UUID operationPlanId,
        Boolean authorized,
        String confirmationNote,
        @NotBlank String otpCode) {
}
