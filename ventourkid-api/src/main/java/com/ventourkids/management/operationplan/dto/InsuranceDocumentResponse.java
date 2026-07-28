package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.InsuranceStatus;

import java.time.Instant;
import java.util.UUID;

public record InsuranceDocumentResponse(
        UUID id,
        String originalFilename,
        String url,
        Instant uploadedAt,
        UUID uploadedByAccountId,
        InsuranceStatus status,
        Instant verifiedAt,
        UUID verifiedByAccountId) {
}
