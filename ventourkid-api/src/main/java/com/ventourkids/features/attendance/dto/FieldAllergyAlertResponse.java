package com.ventourkids.features.attendance.dto;

import com.ventourkids.features.roster.entity.MedicalSeverity;

import java.util.UUID;

/**
 * Minimal medical disclosure for a field participant: food allergy only, scoped
 * to the vehicle(s) assigned to the authenticated actor.
 */
public record FieldAllergyAlertResponse(
        UUID rosterStudentId,
        String fullName,
        String className,
        UUID operationVehicleId,
        String vehicleLabel,
        MedicalSeverity severity,
        String foodAllergies,
        String dietaryRestrictions,
        String emergencyNote) {
}
