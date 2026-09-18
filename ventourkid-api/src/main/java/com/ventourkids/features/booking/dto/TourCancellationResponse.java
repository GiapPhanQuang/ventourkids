package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import com.ventourkids.features.booking.entity.TourCancellationPolicyBand;
import com.ventourkids.features.booking.entity.TourCancellationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TourCancellationResponse(
        UUID id,
        UUID bookingId,
        UUID operationPlanId,
        UUID contractId,
        TourCancellationStatus status,
        TourCancellationGrounds grounds,
        Integer daysUntilTour,
        TourCancellationPolicyBand policyBand,
        String bandDescription,
        BigDecimal depositAmount,
        BigDecimal amountPaid,
        BigDecimal fixedFee,
        BigDecimal nonRefundableCost,
        BigDecimal suggestedRefund,
        BigDecimal actualRefund,
        String reason,
        String requestedBy,
        String requestChannel,
        Instant executedAt,
        Instant rejectedAt,
        String rejectionReason,
        Instant createdAt) {
}
