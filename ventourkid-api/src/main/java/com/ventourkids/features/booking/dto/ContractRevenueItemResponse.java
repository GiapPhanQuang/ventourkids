package com.ventourkids.features.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Signed-contract revenue row for sales reporting (tour revenue or cancellation retained income). */
public record ContractRevenueItemResponse(
        UUID contractId,
        UUID bookingId,
        String schoolName,
        String desiredTourDate,
        /** Display amount: confirmed total for TOUR, retained (paid − refund) for CANCELLATION. */
        BigDecimal confirmedTotalAmount,
        BigDecimal confirmedDepositAmount,
        String currency,
        Instant revenueRecognizedAt,
        Instant amountsConfirmedAt,
        /** TOUR = active recognized contract; CANCELLATION = TERMINATED with executed late cancel. */
        String revenueKind,
        BigDecimal actualRefund,
        BigDecimal retainedAmount) {
}
