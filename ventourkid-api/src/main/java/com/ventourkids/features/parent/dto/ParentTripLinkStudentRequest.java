package com.ventourkids.features.parent.dto;

import java.time.LocalDate;

public record ParentTripLinkStudentRequest(
        String identityNumber,
        String fullName,
        LocalDate dateOfBirth
) {
}
