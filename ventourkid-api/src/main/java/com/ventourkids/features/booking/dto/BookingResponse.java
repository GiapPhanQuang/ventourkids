package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        BookingStatus status,
        UUID tourPackageId,
        UUID schoolRepresentativeProfileId,
        UUID salesStaffProfileId,
        int expectedStudentCount,
        String targetGrade,
        LocalDate desiredTourDate,
        String specialRequirements,
        Instant createdAt,
        Instant updatedAt) {
}
