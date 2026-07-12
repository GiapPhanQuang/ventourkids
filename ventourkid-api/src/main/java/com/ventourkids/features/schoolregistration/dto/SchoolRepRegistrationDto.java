package com.ventourkids.features.schoolregistration.dto;

import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.identity.entity.SchoolStatus;

import java.time.Instant;
import java.util.UUID;

public record SchoolRepRegistrationDto(
        UUID id,
        String fullName,
        String schoolName,
        String email,
        String phone,
        RegistrationRequestStatus status,
        Instant submittedAt,
        String positionTitle,
        String department,
        String reason,
        String schoolAddress,
        String schoolPhone,
        String schoolEmail,
        String websiteUrl,
        SchoolStatus schoolStatus,
        boolean existingSchoolSelected
) {}
