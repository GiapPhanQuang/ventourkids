package com.ventourkids.features.roster.dto;

import java.time.LocalDate;

/**
 * Sanitized roster row parsed from an upload file.
 *
 * @param notes                 optional free-text notes
 * @param foodAllergies         optional structured food allergy text
 * @param medicalSeverity       optional NONE|LOW|MEDIUM|CRITICAL (or Vietnamese synonyms)
 * @param dietaryRestrictions   optional diet restrictions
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
        String className,
        String notes,
        String foodAllergies,
        String medicalSeverity,
        String dietaryRestrictions) {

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
        this(rowNumber, fullName, studentCode, identityNumber, dateOfBirth, gender, parentName, parentPhone,
                className, notes, null, null, null);
    }
}
