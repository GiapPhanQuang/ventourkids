package com.ventourkids.features.facevector.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record FaceAttendanceCaptureResponse(
        UUID logId,
        String result,
        UUID detectedRosterStudentId,
        UUID matchedRosterStudentId,
        BigDecimal confidence,
        Integer processingTimeMs,
        List<FaceSearchResult> candidates
) {
}
