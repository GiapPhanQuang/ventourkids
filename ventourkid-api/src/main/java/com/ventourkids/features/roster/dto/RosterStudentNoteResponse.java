package com.ventourkids.features.roster.dto;

import java.util.UUID;

/** Decrypted special notes for opplan Notes tab (only students that have notes). */
public record RosterStudentNoteResponse(
        UUID id,
        String fullName,
        String fullNameMasked,
        String className,
        String notes,
        UUID operationVehicleId) {
}
