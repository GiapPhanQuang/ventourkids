package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import com.ventourkids.features.booking.entity.TourCancellationPolicyBand;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record TourCancellationQuoteResponse(
        UUID bookingId,
        LocalDate desiredTourDate,
        int daysUntilTour,
        TourCancellationGrounds grounds,
        TourCancellationPolicyBand policyBand,
        String description,
        BigDecimal depositAmount,
        BigDecimal amountPaid,
        BigDecimal fixedFee,
        BigDecimal nonRefundableCost,
        BigDecimal suggestedRefund,
        BigDecimal retainedAmount,
        UUID contractId,
        boolean hasOpenRequest) {
}
