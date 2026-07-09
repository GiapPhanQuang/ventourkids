package com.ventourkids.features.media.dto;

import com.ventourkids.features.media.entity.FaceMatchStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record FaceMatchResponse(
        UUID id,
        UUID studentId,
        String studentDisplayName,
        BigDecimal confidence,
        String boundingBox,
        String provider,
        FaceMatchStatus matchStatus
) {
}
