package com.ventourkids.features.parent.dto;

import java.util.List;
import java.util.UUID;

/**
 * Batch response for field-adult invitations (Track B).
 */
public record FieldInvitationBatchResponse(
        UUID operationPlanId,
        List<FieldInvitationItemResult> results,
        Summary summary
) {
    public record Summary(
            int invited,
            int resent,
            int linkedExisting,
            int skippedNoPhone,
            int skippedRole,
            int failed
    ) {}
}
