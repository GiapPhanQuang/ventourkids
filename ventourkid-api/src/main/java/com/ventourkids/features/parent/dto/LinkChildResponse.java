package com.ventourkids.features.parent.dto;

import java.util.UUID;

public record LinkChildResponse(
        UUID linkId,
        UUID studentId,
        String studentName,
        String schoolName,
        String grade,
        String linkStatus
) {
}
