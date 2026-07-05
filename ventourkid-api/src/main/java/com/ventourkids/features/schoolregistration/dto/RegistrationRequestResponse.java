package com.ventourkids.features.schoolregistration.dto;

import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import java.util.UUID;

public record RegistrationRequestResponse(
        UUID requestId,
        RegistrationRequestStatus status,
        String message
) {}
