package com.ventourkids.features.roster.event;

import java.util.UUID;

/**
 * Published (AFTER_COMMIT) when a roster student's shared medical note is updated, so the other
 * trip stakeholders are notified. Parent-authored updates notify guide + teacher; teacher-authored
 * updates (future) notify parent + guide. The actor is always excluded from the recipients.
 */
public record MedicalNoteChangedEvent(
        UUID rosterStudentId,
        UUID operationPlanId,
        String studentNameMasked,
        UUID actorAccountId,
        String actorRole) {
}
