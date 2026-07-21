package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;

/**
 * Sanitized accompanying-adult row parsed from an upload file.
 *
 * @param rowNumber          original spreadsheet row number (1-based in sheet)
 * @param sheetName          source sheet name for error context
 * @param fullName           adult full name
 * @param participantRole    TEACHER / ACCOMPANYING_PARENT / TOUR_GUIDE / MEDICAL_STAFF
 * @param phone              contact phone (required for identity + parent OTP)
 * @param assignedClassName  optional class this adult is assigned to supervise
 */
public record AccompanyingRow(
        int rowNumber,
        String sheetName,
        String fullName,
        AccompanyingParticipantRole participantRole,
        String phone,
        String assignedClassName) {
}
