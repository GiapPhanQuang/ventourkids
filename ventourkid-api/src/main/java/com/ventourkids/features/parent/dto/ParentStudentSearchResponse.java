package com.ventourkids.features.parent.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ParentStudentSearchResponse(
        UUID rosterStudentId,
        UUID studentId,
        UUID operationPlanId,
        UUID bookingId,
        String studentCode,
        String fullName,
        LocalDate dateOfBirth,
        UUID schoolId,
        String schoolName,
        String className,
        String tourName,
        LocalDate plannedDate,
        boolean alreadyLinked
) {
}
