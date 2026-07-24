package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record LinkChildRequest(
        @NotBlank String studentCode,
        @NotBlank String fullName,
        @NotNull LocalDate dateOfBirth,
        @NotBlank String schoolCode
) {
}
