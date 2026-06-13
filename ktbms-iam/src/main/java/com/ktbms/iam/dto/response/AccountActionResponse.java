package com.ktbms.iam.dto.response;

import java.util.UUID;

/** Response for lock/unlock actions. */
public record AccountActionResponse(UUID userId, String status, String message) {}
