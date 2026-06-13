package com.ktbms.iam.dto.response;

import java.util.UUID;

/** UC-AUTH-07: Anonymization request/result response. */
public record AnonymizationResponse(UUID requestId, String status, String message) {}
