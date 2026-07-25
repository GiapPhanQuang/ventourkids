package com.ventourkids.features.parent.dto;

import java.util.UUID;

/**
 * Per-student result returned in the batch invitation response.
 */
public record ParentInvitationItemResult(
        UUID rosterStudentId,
        String studentDisplayName,
        /** Masked phone number, e.g. "****4567". Null if phone missing. */
        String parentPhoneMasked,
        UUID accountId,
        UUID invitationId,
        /**
         * Outcome code:
         * INVITED | RESENT | LINKED_EXISTING_ACTIVE | SKIPPED_NO_PHONE | FAILED
         */
        String outcome,
        /** Non-null only when outcome = FAILED. */
        String errorCode,
        String errorMessage
) {}
