package com.ventourkids.features.parent.dto;

import java.util.List;
import java.util.UUID;

/**
 * Request body for the batch field-adult invitation endpoint (Track B — TEACHER/ACCOMPANYING_PARENT).
 */
public record FieldInvitationRequest(
        List<UUID> accompanyingIds
) {}
