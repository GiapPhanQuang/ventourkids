package com.ventourkids.features.parent.dto;

import java.util.List;
import java.util.UUID;

/**
 * Request body for the batch parent invitation endpoint (Track A — guardian).
 */
public record ParentInvitationRequest(
        List<UUID> rosterStudentIds
) {}
