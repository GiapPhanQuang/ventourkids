package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.MedicalSeverity;

import java.time.Instant;
import java.util.UUID;

public record RosterStudentMedicalResponse(
        UUID rosterStudentId,
        String fullName,
        String fullNameMasked,
        String className,
        UUID operationVehicleId,
        boolean hasMedicalCondition,
        MedicalSeverity severity,
        String foodAllergies,
        String otherAllergies,
        String chronicConditions,
        String medications,
        String dietaryRestrictions,
        String emergencyNote,
        String notes,
        Instant updatedAt) {
}
