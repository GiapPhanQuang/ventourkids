package com.ventourkids.features.parent.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ParentTripLinkActivityResponse(
        UUID operationPlanId,
        UUID bookingId,
        String schoolName,
        String tourName,
        LocalDate tourDate,
        String parentPhoneMasked,
        long pendingStudentCount,
        boolean linkAllowed,
        String blockingReason
) {
}
