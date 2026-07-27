package com.ventourkids.features.authorization.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.UUID;

/**
 * Batch upsert of authorization scopes. OFFLINE / unmanaged School Rep requires phone attestation.
 */
public record RecordAuthorizationsRequest(
        @NotEmpty @Valid List<AuthorizationRecordItemRequest> records,
        Boolean schoolConfirmedViaPhone,
        String confirmationNote,
        String reason,
        UUID evidenceDocumentId) {
}
