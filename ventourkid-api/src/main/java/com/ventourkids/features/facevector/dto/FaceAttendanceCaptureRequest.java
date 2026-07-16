package com.ventourkids.features.facevector.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record FaceAttendanceCaptureRequest(
        @NotNull UUID tourId,
        @NotNull UUID schoolId,
        UUID groupId,
        UUID checkpointId,
        UUID attendanceSessionId,
        String inputImageUrl,
        List<Double> embedding,
        Integer topK,
        BigDecimal matchThreshold
) {
}
