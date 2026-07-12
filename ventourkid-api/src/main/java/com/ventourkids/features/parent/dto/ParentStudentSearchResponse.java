package com.ventourkids.features.parent.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ParentStudentSearchResponse(
        UUID studentId,
        String studentCode,
        String fullName,
        LocalDate dateOfBirth,
        UUID schoolId,
        String schoolName,
        String className,
        boolean linked
) {
}
