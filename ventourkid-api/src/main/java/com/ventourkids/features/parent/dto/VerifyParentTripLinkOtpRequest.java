package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyParentTripLinkOtpRequest(
        @NotBlank(message = "{validation.otp.required}")
        @Pattern(regexp = "\\d{6}", message = "{validation.otp.format}")
        String otpCode
) {
}
