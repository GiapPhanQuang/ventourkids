package com.ventourkids.features.identity.schoolregistration.dto;

import java.util.UUID;

public record VerifyPhoneOtpCommand(
        UUID requestId,
        String phone,
        String otpCode
) {}
