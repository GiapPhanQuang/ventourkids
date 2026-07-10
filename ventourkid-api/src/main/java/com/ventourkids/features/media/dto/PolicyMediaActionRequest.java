package com.ventourkids.features.media.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PolicyMediaActionRequest(
        @NotBlank
        @Size(max = 500)
        String reason
) {
}
