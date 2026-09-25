package com.ventourkids.features.parent.dto;

import java.time.LocalDate;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ChildProfileResponse(
        UUID rosterStudentId,
        UUID studentId,
        UUID operationPlanId,
        UUID bookingId,
        String tourName,
        LocalDate plannedDate,
        String tripLinkStatus,
        Instant expiresAt,
        String fullName,
        String displayName,
        LocalDate dateOfBirth,
        String grade,
        String schoolName,
        String className,
        String profileImageUrl,
        String teacherName,
        String medicalNotes,
        String medicalSeverity,
        FaceEnrollment faceEnrollment,
        Map<String, Object> upcomingTour
) {
    public record FaceEnrollment(String status, Instant enrolledAt) {
    }
}
