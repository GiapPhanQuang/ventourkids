package com.ventourkids.features.facevector.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record FaceSearchRequest(
        @NotNull UUID schoolId,
        @NotEmpty List<Double> embedding,
        Integer topK
) {
}
