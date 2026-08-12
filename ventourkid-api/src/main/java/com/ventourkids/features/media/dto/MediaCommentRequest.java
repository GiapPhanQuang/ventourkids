package com.ventourkids.features.media.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MediaCommentRequest(
        @NotBlank
        @Size(max = 500)
        String content
) {
}
