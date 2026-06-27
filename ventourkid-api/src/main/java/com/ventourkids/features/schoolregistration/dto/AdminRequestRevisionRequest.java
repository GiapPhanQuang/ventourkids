package com.ventourkids.features.schoolregistration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminRequestRevisionRequest(
    @NotBlank @Size(max = 1000) String reason
) {}
