package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import com.ventourkids.features.booking.entity.ContractStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ContractResponse(
        UUID id,
        UUID bookingVersionId,
        UUID bookingId,
        String schoolName,
        String tourSummary,
        String desiredTourDate,
        int numberOfStudents,
        /** Proposal-derived total (pricePerStudent × students) for cross-check. */
        BigDecimal totalValue,
        BigDecimal proposalDepositAmount,
        ContractStatus status,
        String content,
        Integer templateVersion,
        List<ContractClauseSnapshot> clauses,
        List<Integer> deviatedClauseIndexes,
        UUID signedDocumentId,
        String signedFileUrl,
        String rejectionReason,
        Instant submittedAt,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt,
        BigDecimal ocrTotalAmount,
        BigDecimal ocrDepositAmount,
        String ocrCurrency,
        BigDecimal ocrConfidence,
        Instant ocrExtractedAt,
        BigDecimal confirmedTotalAmount,
        BigDecimal confirmedDepositAmount,
        String confirmedCurrency,
        Instant amountsConfirmedAt,
        Instant revenueRecognizedAt) {
}
