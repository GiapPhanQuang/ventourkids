package com.ventourkids.features.schoolregistration.dto;

import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import java.time.Instant;

public record RegistrationRequestFilterDto(
        RegistrationRequestStatus status,
        String schoolName,
        String fullName,
        String phone,
        String email,
        Instant dateFrom,
        Instant dateTo
) {}
