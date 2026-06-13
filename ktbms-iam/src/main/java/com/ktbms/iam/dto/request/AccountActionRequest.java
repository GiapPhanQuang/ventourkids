package com.ktbms.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** UC-AUTH-03/04: Admin lock/unlock request. */
public record AccountActionRequest(
    @NotNull UUID targetUserId,
    @NotBlank String reason,
    String correlationId
) {}
