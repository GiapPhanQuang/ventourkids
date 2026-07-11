package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.math.BigDecimal;
import java.util.List;

public record LinkChildByFaceRequest(
        @NotBlank String schoolCode,
        @NotEmpty List<Double> embedding,
        BigDecimal matchThreshold,
        Integer topK,
        String inputImageUrl
) {
}
