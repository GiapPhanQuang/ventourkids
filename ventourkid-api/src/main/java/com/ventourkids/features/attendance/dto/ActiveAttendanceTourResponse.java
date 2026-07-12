package com.ventourkids.features.attendance.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ActiveAttendanceTourResponse(
        UUID tourId,
        String tourName,
        String status,
        LocalDate tourDate,
        UUID schoolId,
        String schoolName,
        int rosterCount
) {
}
