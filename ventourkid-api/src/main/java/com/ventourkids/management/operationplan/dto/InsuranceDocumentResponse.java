package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.InsuranceStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InsuranceDocumentResponse(
        UUID id,
        String originalFilename,
        String url,
        String insurerName,
        String policyNumber,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        Integer coveredParticipantCount,
        Long coverageAmountPerPerson,
        Long premiumFee,
        Instant uploadedAt,
        UUID uploadedByAccountId,
        InsuranceStatus status,
        Instant verifiedAt,
        UUID verifiedByAccountId) {
}
