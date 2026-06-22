package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.Size;

public record AnonymizationCreateRequest(
        @Size(max = 500, message = "{validation.reason.max}")
        String reason
) {
}
