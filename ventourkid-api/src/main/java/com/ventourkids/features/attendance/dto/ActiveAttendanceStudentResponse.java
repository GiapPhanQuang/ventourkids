package com.ventourkids.features.attendance.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ActiveAttendanceStudentResponse(
        UUID rosterStudentId,
        String studentCode,
        String fullName,
        LocalDate dateOfBirth,
        String gender,
        UUID classId,
        String className,
        UUID operationVehicleId,
        String vehicleLabel
) {
}