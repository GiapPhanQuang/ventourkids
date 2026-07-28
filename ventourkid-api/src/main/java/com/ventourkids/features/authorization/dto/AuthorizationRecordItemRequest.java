package com.ventourkids.features.authorization.dto;

import com.ventourkids.features.authorization.entity.AuthorizationScope;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AuthorizationRecordItemRequest(
        @NotNull UUID rosterStudentId,
        @NotNull AuthorizationScope scope,
        @NotNull Boolean authorized) {
}
