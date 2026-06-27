package com.ventourkids.features.identity.schoolregistration.dto;

import java.util.UUID;

public record AdminRegistrationActionCommand(
        UUID requestId,
        String action, // APPROVE, REQUEST_REVISION, REJECT
        String reason
) {}
