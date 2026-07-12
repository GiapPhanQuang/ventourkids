package com.ventourkids.features.parent.dto;

import java.time.LocalDate;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ChildProfileResponse(
        UUID studentId,
        String fullName,
        String displayName,
        LocalDate dateOfBirth,
        String grade,
        String schoolName,
        String className,
        String profileImageUrl,
        String teacherName,
        String medicalNotes,
        FaceEnrollment faceEnrollment,
        Map<String, Object> upcomingTour,
        ConsentSummary consentSummary
) {
    public record FaceEnrollment(String status, Instant enrolledAt) {
    }

    public record ConsentSummary(String faceConsent, String mediaConsent, String trackerConsent) {
    }
}
