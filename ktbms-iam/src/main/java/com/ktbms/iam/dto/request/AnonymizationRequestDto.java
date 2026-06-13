package com.ktbms.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** UC-AUTH-07: Request data anonymization. */
public record AnonymizationRequestDto(
    @NotNull UUID targetUserId,
    @NotBlank String scope,
    String reason,
    String correlationId
) {}
