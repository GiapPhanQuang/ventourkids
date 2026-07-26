package com.ventourkids.features.parent.dto;

import java.util.List;
import java.util.UUID;

/**
 * Response body for the batch parent invitation endpoint.
 */
public record ParentInvitationBatchResponse(
        UUID operationPlanId,
        List<ParentInvitationItemResult> results,
        Summary summary
) {
    public record Summary(
            int invited,
            int resent,
            int linkedExistingActive,
            int skippedNoPhone,
            int failed
    ) {}
}
