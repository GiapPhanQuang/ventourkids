package com.ventourkids.features.parent.dto;

import com.ventourkids.features.facevector.dto.FaceSearchResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record LinkChildByFaceResponse(
        UUID linkId,
        UUID studentId,
        String studentName,
        String schoolName,
        String grade,
        String linkStatus,
        BigDecimal confidence,
        UUID matchedRosterStudentId,
        String verificationMethod,
        List<FaceSearchResult> candidates
) {
}
