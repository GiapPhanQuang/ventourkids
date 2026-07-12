package com.ventourkids.features.roster.dto;

import java.time.LocalDate;

/**
 * Sanitized roster row parsed from an upload file.
 *
 * @param rowNumber   original spreadsheet row number
 * @param fullName    student full name
 * @param studentCode optional school student code
 * @param identityNumber optional student identity number
 * @param dateOfBirth optional date of birth
 * @param gender      optional gender label
 * @param parentName  optional parent name
 * @param parentPhone optional parent phone
 * @param className   target class name
 * @param notes       optional row notes; never persisted to logs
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
        String notes) {
}
