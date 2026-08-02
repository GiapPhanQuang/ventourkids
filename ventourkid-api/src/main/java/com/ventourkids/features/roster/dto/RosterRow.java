package com.ventourkids.features.roster.dto;

import java.time.LocalDate;

/**
 * Sanitized roster row parsed from an upload file.
 *
 * @param notes                 optional free-text notes ("Lưu ý đặc biệt")
 * @param foodAllergies         optional structured food allergy (not in default school template)
 * @param medicalSeverity       optional NONE|LOW|MEDIUM|CRITICAL
 * @param dietaryRestrictions   optional diet restrictions
 * @param vehicleLabel          school bus number / label ("Số xe")
 * @param vehicleType           optional bus type ("Loại Xe", e.g. Xe 45 chỗ)
 */
public record RosterRow(
        int rowNumber,
        String fullName,
        String studentCode,
        String identityNumber,
        LocalDate dateOfBirth,
        String gender,
        String parentName,
        String parentPhone,
        String parentEmail,
        String className,
        String notes,
        String foodAllergies,
        String medicalSeverity,
        String dietaryRestrictions,
        String vehicleLabel,
        String vehicleType) {

    /** Back-compat for tests that only pass notes. */
    public RosterRow(
            int rowNumber,
            String fullName,
            String studentCode,
            String identityNumber,
            LocalDate dateOfBirth,
            String gender,
            String parentName,
            String parentPhone,
            String className,
            String notes) {
        this(rowNumber, fullName, studentCode, identityNumber, dateOfBirth, gender, parentName, parentPhone, null,
                className, notes, null, null, null, null, null);
    }

    /** Back-compat for medical fields without vehicle. */
    public RosterRow(
            int rowNumber,
            String fullName,
            String studentCode,
            String identityNumber,
            LocalDate dateOfBirth,
            String gender,
            String parentName,
            String parentPhone,
            String className,
            String notes,
            String foodAllergies,
            String medicalSeverity,
            String dietaryRestrictions) {
        this(rowNumber, fullName, studentCode, identityNumber, dateOfBirth, gender, parentName, parentPhone, null,
                className, notes, foodAllergies, medicalSeverity, dietaryRestrictions, null, null);
    }

    /** Back-compat for vehicle label without type. */
    public RosterRow(
            int rowNumber,
            String fullName,
            String studentCode,
            String identityNumber,
            LocalDate dateOfBirth,
            String gender,
            String parentName,
            String parentPhone,
            String className,
            String notes,
            String foodAllergies,
            String medicalSeverity,
            String dietaryRestrictions,
            String vehicleLabel) {
        this(rowNumber, fullName, studentCode, identityNumber, dateOfBirth, gender, parentName, parentPhone, null,
                className, notes, foodAllergies, medicalSeverity, dietaryRestrictions, vehicleLabel, null);
    }
}
