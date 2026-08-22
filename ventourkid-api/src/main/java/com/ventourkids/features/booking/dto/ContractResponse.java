package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.ContractStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ContractResponse(
        UUID id,
        UUID bookingVersionId,
        UUID bookingId,
        String schoolName,
        String tourSummary,
        String desiredTourDate,
        int numberOfStudents,
        int numberOfTeachers,
        int numberOfParents,
        BigDecimal pricePerStudent,
        BigDecimal pricePerTeacher,
        BigDecimal pricePerParent,
        BigDecimal studentAmount,
        BigDecimal teacherAmount,
        BigDecimal parentAmount,
        /** Proposal-derived expected total (HS + GV + PH) for cross-check. */
        BigDecimal totalValue,
        BigDecimal proposalDepositAmount,
        ContractStatus status,
        String content,
        Integer templateVersion,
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
