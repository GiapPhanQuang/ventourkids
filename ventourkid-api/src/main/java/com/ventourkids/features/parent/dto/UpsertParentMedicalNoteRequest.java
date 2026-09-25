package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.Size;

/** Parent medical note and danger level for a linked child's trip. Blank note clears the text. */
public record UpsertParentMedicalNoteRequest(
        @Size(max = 1000, message = "Medical note must be at most 1000 characters") String note,
        String severity) {
}
