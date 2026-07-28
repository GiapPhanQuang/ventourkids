package com.ventourkids.features.authorization.dto;

import com.ventourkids.features.authorization.entity.AuthorizationScope;

import java.time.Instant;
import java.util.UUID;

public record AuthorizationRecordResponse(
        UUID id,
        UUID operationPlanId,
        UUID rosterStudentId,
        AuthorizationScope scope,
        boolean authorized,
        String confirmationChannel,
        String confirmationNote,
        String reason,
        UUID evidenceDocumentId,
        UUID confirmedBy,
        Instant confirmedAt) {
}
