package com.ventourkids.features.attendance.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record TourAttendanceHistoryResponse(
        UUID tourId,
        String tourName,
        String status,
        LocalDate tourDate,
        UUID schoolId,
        String schoolName,
        int rosterCount,
        List<ActivityHistory> activities
) {
    public record ActivityHistory(
            UUID planItemId,
            UUID checkpointId,
            String title,
            String activityName,
            String destinationName,
            String checkpointName,
            String checkpointKind,
            String itemKind,
            String legType,
            Instant plannedStart,
            Instant plannedEnd,
            UUID operationVehicleId,
            String vehicleLabel,
            Map<String, Integer> summary,
            List<SessionHistory> sessions,
            List<StudentHistory> students
    ) {
    }

    public record SessionHistory(
            UUID sessionId,
            String sessionName,
            String sessionType,
            String status,
            Instant startedAt,
            Instant closedAt,
            String startedByName
    ) {
    }

    public record StudentHistory(
            UUID rosterStudentId,
            String studentCode,
            String fullName,
            String className,
            String gender,
            UUID operationVehicleId,
            String vehicleLabel,
            String status,
            String method,
            BigDecimal confidence,
            Instant recordedAt,
            UUID markedByAccountId,
            String markedByName,
            String overrideReason,
            Instant overriddenAt,
            UUID sessionId,
            String sessionName
    ) {
    }
}
