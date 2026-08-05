package com.ventourkids.features.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Signed-contract revenue row for sales reporting. */
public record ContractRevenueItemResponse(
        UUID contractId,
        UUID bookingId,
        String schoolName,
        String desiredTourDate,
        BigDecimal confirmedTotalAmount,
        BigDecimal confirmedDepositAmount,
        String currency,
        Instant revenueRecognizedAt,
        Instant amountsConfirmedAt) {
}
