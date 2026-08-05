package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Active tour card for GV/HDV dashboards. {@code tourId} is operation_plans.id, so
 * {@link #status()} is a display-oriented operational code (plan/closing preferred over booking) —
 * returning the raw booking status previously showed "CONFIRMED" for a plan still in PLANNING.
 * {@code bookingStatus} keeps the booking status for clients that need it.
 */
public record ActiveAttendanceTourResponse(
        UUID tourId,
        String tourName,
        String status,
        LocalDate tourDate,
        UUID schoolId,
        String schoolName,
        int rosterCount,
        String bookingStatus,
        String operationPlanStatus,
        String closingChecklistStatus,
        Instant completedAt
) {
}
