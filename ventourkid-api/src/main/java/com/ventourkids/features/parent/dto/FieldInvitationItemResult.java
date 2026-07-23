package com.ventourkids.features.parent.dto;

import java.util.UUID;

/**
 * Per-row result for field-adult invitation batch.
 */
public record FieldInvitationItemResult(
        UUID accompanyingId,
        String fullNameMasked,
        String phoneMasked,
        String participantRole,
        UUID accountId,
        UUID invitationId,
        UUID tripFieldGrantId,
        /** INVITED | RESENT | LINKED_EXISTING | SKIPPED_NO_PHONE | SKIPPED_ROLE | FAILED */
        String outcome,
        String errorCode,
        String errorMessage
) {}
