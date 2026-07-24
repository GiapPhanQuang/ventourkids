package com.ventourkids.management.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateS3ObjectRequest(
        @NotBlank @Size(max = 1024) String newKey,
        Boolean overwrite,
        String reason
) {
}
