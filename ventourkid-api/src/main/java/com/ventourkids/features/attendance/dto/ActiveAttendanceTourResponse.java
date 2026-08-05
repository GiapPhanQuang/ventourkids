package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Active tour card for GV/HDV dashboards.
 * {@link #status()} is a display-oriented code (plan/closing preferred over booking).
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
