package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.RosterStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Student row displayed in a booking roster list.
 */
public record RosterStudentResponse(
        UUID id,
        UUID bookingId,
        UUID importBatchId,
        int rowNumber,
        String fullName,
        String fullNameMasked,
        String dateOfBirth,
        String gender,
        String className,
        String normalizedClassName,
        String parentName,
        String parentPhone,
        String parentPhoneMasked,
        String parentEmail,
        String notes,
        RosterStatus rosterStatus,
        Instant createdAt,
        Instant updatedAt,
        /** Active vehicle assignment from operation_vehicle_rosters; null if unassigned. */
        UUID operationVehicleId,
        /**
         * Face enrollment completeness: {@code ACTIVE}, {@code ENROLLING},
         * {@code NEEDS_RECAPTURE}, or {@code NOT_ENROLLED}.
         */
        String faceEnrollmentStatus) {
}
