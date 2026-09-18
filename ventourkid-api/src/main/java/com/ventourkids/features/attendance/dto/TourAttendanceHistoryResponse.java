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
            String startedByName,
            UUID operationVehicleId,
            String vehicleLabel,
            // Per-session attendance snapshot, scoped to just this session's own vehicle and own
            // records (not merged with any other session/vehicle at this checkpoint) — lets the
            // app drill into "what did attendance look like on this one bus, in this one session"
            // instead of only ever showing the one latest/preferred record merged across every
            // vehicle and every session ever opened here.
            List<StudentHistory> students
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
