package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        /** Human-friendly name = school name + up to 2 notable destinations (from the latest proposal). */
        String displayName,
        BookingStatus status,
        /** ONLINE: trường dùng hệ thống; OFFLINE: sale quản lý toàn bộ (ADR-ALT-01). */
        BookingChannel channel,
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
