package com.ventourkids.features.facevector.dto;

import java.time.LocalDate;
import java.util.UUID;

/** Plan due for a D-N face-enrollment reminder (consented students still missing embeddings). */
public record FaceEnrollmentReminderCandidate(
        UUID planId,
        UUID bookingId,
        UUID leadOperatorStaffProfileId,
        LocalDate tourDate,
        int daysBefore,
        long missingCount
) {
}
