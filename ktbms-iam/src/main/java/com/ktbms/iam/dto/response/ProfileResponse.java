package com.ktbms.iam.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** UC-AUTH-05: Own profile view response (BR-65: sensitive fields masked). */
public record ProfileResponse(
    UUID userId,
    String displayName,
    String emailMasked,
    String phoneMasked,
    String status,
    String authProvider,
    List<String> roles,
    Instant createdAt,
    Instant updatedAt
) {}
