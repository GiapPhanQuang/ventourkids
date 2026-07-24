package com.ventourkids.management.operationplan.dto;

import java.time.Instant;
import java.util.UUID;

public record InsuranceDocumentResponse(
        UUID id,
        String originalFilename,
        String url,
        Instant uploadedAt,
        UUID uploadedByAccountId) {
}
