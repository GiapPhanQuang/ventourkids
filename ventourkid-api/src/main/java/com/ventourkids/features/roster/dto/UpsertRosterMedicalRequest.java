package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.MedicalSeverity;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record UpsertRosterMedicalRequest(
        Boolean hasMedicalCondition,
        @NotNull MedicalSeverity severity,
        String foodAllergies,
        String otherAllergies,
        String chronicConditions,
        String medications,
        String dietaryRestrictions,
        String emergencyNote) {
}
