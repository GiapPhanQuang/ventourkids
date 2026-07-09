package com.ventourkids.features.media.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ModerateMediaRequest(
        @NotBlank
        @Pattern(regexp = "APPROVE|REJECT")
        String decision,

        @Size(max = 500)
        String reason
) {
}
