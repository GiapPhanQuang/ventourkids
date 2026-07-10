package com.ventourkids.management.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateSystemPolicyRequest(
        @NotBlank @Size(max = 500) String value,
        String reason
) {
}
