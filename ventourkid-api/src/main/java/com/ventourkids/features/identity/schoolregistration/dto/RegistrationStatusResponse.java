package com.ventourkids.features.identity.schoolregistration.dto;

import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import java.util.UUID;

public record RegistrationStatusResponse(
    UUID requestId,
    RegistrationRequestStatus status
) {}
