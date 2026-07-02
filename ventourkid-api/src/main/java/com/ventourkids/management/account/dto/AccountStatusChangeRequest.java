package com.ventourkids.management.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountStatusChangeRequest(
        @NotBlank(message = "{validation.reason.required}")
        @Size(max = 500, message = "{validation.reason.max}")
        String reason
) {
}
