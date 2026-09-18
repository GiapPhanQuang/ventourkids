package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.Size;

/** Parent-authored free-text medical note for a linked child's trip. Blank/null clears the note. */
public record UpsertParentMedicalNoteRequest(
        @Size(max = 1000, message = "Medical note must be at most 1000 characters") String note) {
}
