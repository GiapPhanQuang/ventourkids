package com.ventourkids.management.blog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BlogCommentRequest(
        @NotBlank
        @Size(max = 1000)
        String content
) {
}
