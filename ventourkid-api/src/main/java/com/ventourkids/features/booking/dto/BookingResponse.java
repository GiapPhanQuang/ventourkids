package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        /** Human-friendly name = school name + up to 2 notable destinations (from the latest proposal). */
        String displayName,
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
