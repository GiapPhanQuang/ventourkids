package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** TM execute late cancellation (or approve open request). */
public record ExecuteTourCancellationRequest(
        @NotNull TourCancellationGrounds grounds,
        @NotBlank String reason,
        BigDecimal amountPaid,
        BigDecimal fixedFee,
        BigDecimal nonRefundableCost,
        BigDecimal actualRefund,
        String overrideNote,
        String requestedBy,
        String requestChannel) {
}
